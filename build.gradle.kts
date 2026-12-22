import cloche.standard.*
import earth.terrarium.cloche.api.target.MinecraftTarget
import earth.terrarium.cloche.tasks.GenerateForgeModsToml
import erratum.*
import org.gradle.api.attributes.java.TargetJvmVersion

plugins { id("cloche.standard") }

base { archivesName.set("erratum") }
val owner = project
val iconDirectory = "assets/erratum"
val fabricIcon = "erratum-64.png"
val forgeIcon = "erratum-512.png"

// Early loader services must be visible before JarJar discovers nested mods.
val preloadingTricks = configurations.create("preloadingTricks") { isCanBeConsumed = false }
val preloadingVersion = "4.0.1"
dependencies { add(preloadingTricks.name, "maven.modrinth:preloading-tricks:$preloadingVersion") }

fun MinecraftTarget.configureVersion(row: Version) {
    minecraftVersion.set(row.game)
    // No external mod Mixins are needed on the compile classpath.
    mixinPreapplication.set(false)
    if (row.javaRelease < 25) mappings { official() }
    configurePlatformSources(this, row)
    val iconFile = if (name.startsWith("fabric")) fabricIcon else forgeIcon
    metadata.icon.set("$iconDirectory/$iconFile")
    tasks.named<ProcessResources>(sourceSet.processResourcesTaskName) {
        from(iconFile) { into(iconDirectory) }
    }
    // Forge scans the entire outer archive. Keep its classes readable on Java 17.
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
    val neoClient = name.startsWith("neoforge")
    val clientTarget = requireNotNull(featureName)
    runs {
        client {
            if (neoClient) {
                val stage = stagePreloaderFor(clientTarget, workingDirectory, preloadingTricks)
                runTask.configure { dependsOn(stage) }
            }
        }
    }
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
                sourceSet.java.srcDir("src/forge/common/java")
                languageSupport(owner)
                mixinExtras(owner, "0.5.5")
            }
        } else {
            neos += neoforge("neoforge:${row.target}") {
                loaderVersion.set(neoVersion)
                configureVersion(row)
                sourceSet.java.srcDirs("src/neoforge/common/java", "src/neoforge/compat/java")
                languageSupport(owner, languageLoaderVersion = "3")
                metadata.dependency {
                    modId.set("preloading_tricks")
                    version { start.set(preloadingVersion); startInclusive.set(true) }
                }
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
        forgeBundle.includeJarTask.configure {
            manifest.attributes("ForgeVariant" to "LexForge")
            destinationDirectory.set(layout.buildDirectory.dir("libs/intermediates"))
        }
        neoBundle.includePart(forgeBundle, trimShared = false)
        finalJar { parts(fabricBundle, neoBundle) }
    }

    configureGameTests(this, preloadingTricks)
}

// Cloche custom properties go under modproperties, but NeoForge reads iconFile from mods.
tasks.withType<GenerateForgeModsToml>().configureEach {
    doLast {
        val descriptor = output.get().asFile
        if (descriptor.name == "neoforge.mods.toml") {
            val text = descriptor.readText()
            val logo = "logoFile = \"$iconDirectory/$forgeIcon\""
            if (logo in text) descriptor.writeText(text.replace(logo, "$logo\niconFile = \"$iconDirectory/$forgeIcon\""))
        }
    }
}

// Forge 47 discovers the nested LexForge mod through this code-free outer descriptor.
val containerResources = tasks.register("containerResources") {
    val descriptor = layout.buildDirectory.file("generated/container/META-INF/mods.toml")
    val release = project.version.toString()
    inputs.property("version", release)
    inputs.property("logoFile", "$iconDirectory/$forgeIcon")
    outputs.file(descriptor)
    doLast {
        descriptor.get().asFile.writeText("""
            modLoader="lowcodefml"
            loaderVersion="[47,)"
            license="ARR"

            [[mods]]
            modId="erratum_container"
            version="$release"
            displayName="Erratum Container"
            logoFile="$iconDirectory/$forgeIcon"
        """.trimIndent() + "\n")
    }
}

tasks.named<Jar>("finalJar") {
    from(containerResources) { into("META-INF") }
    from(fabricIcon) { into(iconDirectory) }
}

tasks.named<Jar>("finalSourcesJar") {
    destinationDirectory.set(layout.buildDirectory.dir("libs/intermediates"))
    // Preserve the source roots of same-named implementations across mappings.
    val root = projectDir
    // Loader-specific adapters otherwise appear only as relocated generated sources.
    from("src/neoforge") { include("*/java/**/*.java") }
    eachFile {
        path = file.relativeTo(root).invariantSeparatorsPath
        if (path.startsWith("src/test/")) exclude()
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}


apply(from = "gradle/diagnostics.gradle.kts")
