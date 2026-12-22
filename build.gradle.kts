import cloche.standard.*
import earth.terrarium.cloche.api.target.MinecraftTarget
import erratum.Version
import erratum.versions
import org.gradle.api.attributes.java.TargetJvmVersion
import net.msrandom.minecraftcodev.runs.task.WriteClasspathFile

plugins { id("cloche.standard") }

base { archivesName.set("erratum") }
val owner = project
val gameTest = tasks.register("gameTest") {
    group = "verification"
    description = "Run the Erratum GameTests"
}

val distribution = files(tasks.withType<Jar>().matching { it.name == "finalJar" })

fun MinecraftTarget.configureErratumGameTests(platform: String) {
    val testDir = layout.buildDirectory.dir("gametest-native/$featureName")
    val fabric = platform == "fabric"
    test {
        sourceSet.java.srcDirs("src/gametest/shared/java", "src/gametest/$platform/java")
        sourceSet.resources.srcDir("src/gametest/$platform/resources")
        if (fabric) {
            configurations.named("modVersionFabric261TestImplementation") {
                extendsFrom(configurations.getByName("modVersionFabric261Implementation"))
            }
        } else tasks.named("generateVersionForge201TestModsToml") { enabled = false }
    }
    developmentTarget(owner)
    runs {
        test {
            val server = runTask
            gameTest.configure { dependsOn(server) }
            workingDirectory.set(testDir)
            server.configure {
                dependsOn(distribution)
                doFirst { testDir.get().asFile.mkdirs() }
            }
            if (fabric) {
                jvmArguments.add(testDir.map { "-Dfabric-api.gametest.report-file=${it.file("gametest-results.xml").asFile.absolutePath}" })
                jvmArguments.add(distribution.elements.map { "-Dfabric.addMods=${it.single().asFile.absolutePath}" })
            } else {
                val output = sourceSets.getByName("versionForge201Test").output
                environment.put("MOD_CLASSES", providers.provider {
                    output.files.joinToString(File.pathSeparator) { "erratum_test%%${it.absolutePath}" }
                })
                server.configure { dependsOn(output) }
                jvmArguments("-Dforge.enabledGameTestNamespaces=erratum_test")
                val original = tasks.named<WriteClasspathFile>("writeVersionForge201TestLegacyClasspath")
                runTask.configure {
                    val template = layout.projectDirectory.file("src/gametest/forge/empty.snbt")
                    inputs.file(template)
                    doFirst {
                        val file = testDir.get().file("gameteststructures/empty.snbt").asFile
                        file.parentFile.mkdirs()
                        template.asFile.copyTo(file, overwrite = true)
                    }
                }
                // Userdev searches paths by substring. Give client resources a name
                // distinct from the patched forge-<version> game JAR.
                val extra = tasks.register<Copy>("stageForgeGameTestClientExtra") {
                    from(original.map { it.classpath.filter { jar -> jar.name.endsWith("-client-extra.jar") } })
                    into(layout.buildDirectory.dir("gametest-fixtures/forge-resources"))
                    rename { "client-extra.jar" }
                }
                val aligned = tasks.register<WriteClasspathFile>("writeForgeGameTestBootstrapClasspath") {
                    classpath.from(original.map { writer -> writer.classpath.filter {
                        !it.name.startsWith("fmlloader-") && !it.name.endsWith("-client-extra.jar")
                    } })
                    dependsOn(extra)
                    classpath.from(layout.buildDirectory.file("gametest-fixtures/forge-resources/client-extra.jar"))
                    classpath.from(project.sourceSets.named("versionForge201Test").map { set ->
                        set.runtimeClasspath.filter { it.name.startsWith("fmlloader-") }
                    })
                    separator.set(original.flatMap { it.separator })
                    this.output.set(layout.buildDirectory.file("gametest-fixtures/forge-bootstrap-classpath.txt"))
                }
                prop("legacyClassPath.file", aligned.flatMap { it.output }.map { it.asFile.absolutePath })
                runTask.configure { dependsOn(aligned) }
            }
        }
    }
    if (!fabric) dependencies { modRuntimeOnly.add(distribution) }
}

fun MinecraftTarget.configureVersion(row: Version) {
    minecraftVersion.set(row.game)
    // No external mod Mixins are needed on the compile classpath.
    mixinPreapplication.set(false)
    if (row.javaRelease < 25) mappings { official() }
    val dfu = if (row.javaRelease == 17) 6 else 8
    val reload = if (row.reload == "latest" && name.startsWith("neoforge")) "neoLatest" else row.reload
    val roots = listOf(
        "src/shared/java",
        "src/minecraft/${row.source}/java",
        "src/reload/$reload/java",
        "src/dfu/$dfu/java",
    )
    if (name.startsWith("fabric")) {
        sourceSet.java.srcDirs(roots)
        // Fabric Loader selects a nested member using its own Minecraft predicate.
        mixins.from(file("src/shared/resources/erratum.mixins.json"))
    } else {
        // Forge scans the entire outer archive. Keep its classes readable on Java 17.
        val platform = if (row.neoForge == null) "forge" else "neo"
        val suffix = if (platform == "neo") ".v" + row.target.replace(".", "") else ""
        val prefix = "settingdust.erratum.$platform"
        val generated = tasks.register<Sync>("prepare${sourceSet.name.replaceFirstChar { it.uppercase() }}Sources") {
            from(roots)
            into(layout.buildDirectory.dir("generated/platform/${sourceSet.name}"))
            inputs.property("namespace", prefix + suffix)
            filter { line: String -> line.replace("settingdust.erratum", prefix)
                .replace("$prefix.mixin", "$prefix.mixin$suffix") }
            eachFile {
                path = path.replace("settingdust/erratum/", "settingdust/erratum/$platform/")
                    .replace("/mixin/", "/mixin${suffix.replace('.', '/')}/")
            }
        }
        sourceSet.java.srcDir(generated)
        val folder = if (platform == "neo") "neoforge" else platform
        mixins.from(file("src/$folder/resources/erratum.$platform.mixins.json"))
    }
    val release = if (name.startsWith("fabric")) row.javaRelease else 17
    tasks.named<JavaCompile>(sourceSet.compileJavaTaskName) { options.release.set(release) }
    if (row.neoForge != null && name.startsWith("neoforge")) {
        // Resolve the real game libraries even though our own classes target Java 17.
        for (classpath in listOf(sourceSet.compileClasspathConfigurationName, sourceSet.runtimeClasspathConfigurationName)) {
            configurations.named(classpath) {
                attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, row.javaRelease)
            }
        }
    }
    metadata.dependency {
        modId.set("minecraft")
        version {
            start.set(row.first)
            end.set(row.last)
            startInclusive.set(true)
            endExclusive.set(false)
        }
    }
    runs { client() }
}

// Align the older Minecraft stubs with Fabric Loader’s ASM dependency.
configurations.matching { it.name.matches(Regex("fabric21[246].*")) }.configureEach {
    resolutionStrategy.force("org.ow2.asm:asm:9.10.1")
}

cloche {
    metadata {
        modId.set("erratum")
        name.set("Erratum")
    }
    common {}
    val fabrics = mutableListOf<MinecraftTarget>()
    val neos = mutableListOf<MinecraftTarget>()
    lateinit var legacy: MinecraftTarget
    for (row in versions) {
        fabrics += fabric("fabric:${row.target}") {
            loaderVersion.set("0.20.1")
            includedClient()
            configureVersion(row)
        }
        val neoVersion = row.neoForge
        if (neoVersion == null) {
            legacy = forge("forge:${row.target}") {
                loaderVersion.set("47.4.29")
                configureVersion(row)
                sourceSet.java.srcDir("src/forge/java")
                languageSupport(owner)
                mixinExtras(owner, "0.5.5")
            }
        } else {
            neos += neoforge("neoforge:${row.target}") {
                loaderVersion.set(neoVersion)
                configureVersion(row)
                sourceSet.java.srcDir("src/neoforge/java")
                languageSupport(owner, languageLoaderVersion = "3")
            }
        }
    }

    packaging {
        val fabricBundle = fabricContainer("fabricBundle") {
            id = "erratum_container"
            minimumLoader = "0.20"
            members(*fabrics.toTypedArray())
        }
        val forgeBundle = mergeForgeTargets("forgeBundle") {
            members(legacy)
            metadataSource = legacy
            compatibility = MinecraftRange("1.20.1", "1.20.1")
            minimumLoader = "47"
        }
        val neoBundle = mergeForgeTargets("neoBundle") {
            members(*neos.toTypedArray())
            metadataSource = neos.first()
            compatibility = MinecraftRange("1.21", versions.last().last)
            minimumLoader = "3"
        }
        finalJar { parts(fabricBundle, forgeBundle, neoBundle) }
    }

    fabric("version:fabric:26.1") {
        minecraftVersion.set("26.1.2")
        loaderVersion.set("0.20.1")
        mixinPreapplication.set(false)
        includedClient()
        fabricApi(owner, "0.155.4+26.1.2")
        configureErratumGameTests("fabric")
    }
    forge("version:forge:20.1") {
        minecraftVersion.set("1.20.1")
        loaderVersion.set("47.4.29")
        mixinPreapplication.set(false)
        mappings { official() }
        configureErratumGameTests("forge")
    }
    val rootCommon = commonTargets.getByName("common")
    targets.filter { it.name.startsWith("version:") }.forEach { it.dependsOn.remove(rootCommon) }
}

tasks.named<Jar>("finalSourcesJar") {
    destinationDirectory.set(layout.buildDirectory.dir("libs/intermediates"))
    // Preserve the source roots of same-named implementations across mappings.
    val root = projectDir
    eachFile { path = file.relativeTo(root).invariantSeparatorsPath }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}


apply(from = "gradle/diagnostics.gradle.kts")
