import cloche.standard.*
import earth.terrarium.cloche.api.target.MinecraftTarget
import erratum.Version
import erratum.versions
import org.gradle.api.attributes.java.TargetJvmVersion

plugins { id("cloche.standard") }

base { archivesName.set("erratum") }
val owner = project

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
}

tasks.named<Jar>("finalSourcesJar") {
    destinationDirectory.set(layout.buildDirectory.dir("libs/intermediates"))
    // Preserve the source roots of same-named implementations across mappings.
    val root = projectDir
    eachFile { path = file.relativeTo(root).invariantSeparatorsPath }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

apply(from = "gradle/diagnostics.gradle.kts")
