import cloche.standard.*
import earth.terrarium.cloche.api.target.MinecraftTarget
import erratum.*

plugins { id("cloche.standard") }

base { archivesName.set("erratum") }
val owner = project

val preloadingTricks = multiversionDependencies.create("preloadingTricks") {
    group = "maven.modrinth"
    artifact = "preloading-tricks"
    version = "4.0.1"
}

// JarJar filtering needs the standalone JAR in the instance mods directory.
val preloader = configurations.create("preloadingTricks") {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies { add(preloader.name, preloadingTricks.resolve(owner)) }

cloche {
    metadata {
        modId.set("erratum")
        name.set("Erratum")
        license.set("Apache-2.0")
    }
    common {}
    val fabrics = mutableListOf<MinecraftTarget>()
    val neos = mutableListOf<MinecraftTarget>()
    lateinit var legacy: MinecraftTarget
    for (row in versions) {
        fabrics += fabric("fabric:${row.target}") {
            loaderVersion.set("0.20.1")
            includedClient()
            owner.configureVersion(this, row, preloader)
        }
        val neoVersion = row.neoForge
        if (neoVersion == null) {
            legacy = forge("forge:${row.target}") {
                loaderVersion.set("47.4.29")
                owner.configureVersion(this, row, preloader)
                sourceSet.java.srcDir("src/forge/common/java")
                languageSupport(owner)
                mixinExtras(owner, "0.5.5")
            }
        } else {
            neos += neoforge("neoforge:${row.target}") {
                loaderVersion.set(neoVersion)
                owner.configureVersion(this, row, preloader)
                sourceSet.java.srcDirs("src/neoforge/common/java", "src/neoforge/compat/java")
                languageSupport(owner, languageLoaderVersion = "3")
                metadata.dependency {
                    modId.set("preloading_tricks")
                    version { start.set(preloadingTricks.version); startInclusive.set(true) }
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
        }
        neoBundle.includePart(forgeBundle, trimShared = false)
        finalJar { parts(fabricBundle, neoBundle) }
    }

    configureGameTests(this, preloader)
}

configureErratumPackaging()

apply(from = "gradle/diagnostics.gradle.kts")
