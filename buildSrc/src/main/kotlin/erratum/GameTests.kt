package erratum

import cloche.standard.developmentTarget
import cloche.standard.fabricApi
import earth.terrarium.cloche.ClocheExtension
import earth.terrarium.cloche.api.target.MinecraftTarget
import net.msrandom.minecraftcodev.runs.MinecraftRunConfiguration
import net.msrandom.minecraftcodev.runs.task.WriteClasspathFile
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.bundling.Jar
import org.gradle.kotlin.dsl.*
import org.gradle.language.jvm.tasks.ProcessResources
import java.io.File

fun Project.stagePreloaderFor(target: String, directory: Provider<Directory>, preloadingTricks: FileCollection) =
    tasks.register<Copy>("stage${target.replaceFirstChar(Char::uppercase)}Preloader") {
        from(preloadingTricks)
        into(directory.map { it.dir("mods") })
    }

private enum class Suite(val root: String) {
    FABRIC("fabric"), FORGE("forge"), NEO_LEGACY("neoforge/1.21.1"), NEO("neoforge/26.1.2")
}

fun Project.configureGameTests(cloche: ClocheExtension, preloadingTricks: FileCollection) {
    val owner = this
    val sourceSets = extensions.getByType<SourceSetContainer>()
    val gameTest = tasks.register("gameTest") {
        group = "verification"
        description = "Run the Erratum GameTests"
    }
    val neoGameTest = tasks.register("neoGameTest") {
        group = "verification"
        description = "Run the NeoForge GameTests against the universal JAR"
    }

    val distribution = files(tasks.withType<Jar>().matching { it.name == "finalJar" })

    fun MinecraftTarget.configureErratumGameTests(platform: Suite) {
        val testDir = layout.buildDirectory.dir("gametest-native/$featureName")
        val fabric = platform == Suite.FABRIC
        val targetName = requireNotNull(featureName)
        val legacyNeo = platform == Suite.NEO_LEGACY
        val neo = legacyNeo || platform == Suite.NEO
        test {
            val root = "src/test/gametest/${platform.root}"
            sourceSet.java.srcDirs("src/test/gametest/shared/java", "$root/java")
            sourceSet.resources.srcDir("$root/resources")
            if (legacyNeo) tasks.named<ProcessResources>(sourceSet.processResourcesTaskName) {
                from("src/test/gametest/forge/resources") { include("data/**") }
            }
            if (fabric) {
                configurations.named("modVersionFabric261TestImplementation") {
                    extendsFrom(configurations.getByName("modVersionFabric261Implementation"))
                }
            } else {
                tasks.named("generate${targetName.replaceFirstChar(Char::uppercase)}TestModsToml") { enabled = false }
            }
        }
        developmentTarget(owner)
        runs {
            test {
                val server = runTask
                val suite = if (neo) neoGameTest else gameTest
                suite.configure { dependsOn(server) }
                workingDirectory.set(testDir)
                server.configure {
                    dependsOn(distribution)
                    doFirst { testDir.get().asFile.mkdirs() }
                    if (fabric || platform == Suite.NEO) {
                        val report = testDir.map { it.file("gametest-results.xml").asFile }
                        doFirst {
                            val file = report.get()
                            check(!file.exists() || file.delete()) { "Cannot remove stale GameTest report: $file" }
                        }
                        doLast { erratum.verifyGameTestReport(report.get(), fabric) }
                    }
                }
                if (fabric) {
                    jvmArguments.add(testDir.map { "-Dfabric-api.gametest.report-file=${it.file("gametest-results.xml").asFile.absolutePath}" })
                    jvmArguments.add(distribution.elements.map { "-Dfabric.addMods=${it.single().asFile.absolutePath}" })
                } else {
                    val output = sourceSets.getByName("${targetName}Test").output
                    environment.put("MOD_CLASSES", providers.provider {
                        output.files.joinToString(File.pathSeparator) { "erratum_test%%${it.absolutePath}" }
                    })
                    server.configure { dependsOn(output) }
                    if (legacyNeo || !neo) {
                        server.configure {
                            val log = testDir.map { it.file("logs/latest.log").asFile }
                            var started = 0L
                            doLast {
                                val file = log.get()
                                check(file.lastModified() >= started && file.useLines { lines ->
                                    lines.any { it.contains("All 2 required tests passed") }
                                }) { "Server did not report two successful GameTests. See $file" }
                            }
                            doFirst { started = System.currentTimeMillis() }
                        }
                    }
                    if (legacyNeo) {
                        jvmArguments("-Dneoforge.enabledGameTestNamespaces=erratum_test")
                        val stageMod = tasks.register<Sync>("stageNeoLegacyGameTestMod") {
                            from(distribution)
                            from(preloadingTricks)
                            into(testDir.map { it.dir("mods") })
                        }
                        server.configure {
                            dependsOn(stageMod)
                            doFirst {
                                val metadata = layout.buildDirectory.dir("generated/metadata/$targetName").get().asFile
                                setClasspath(classpath.filter { !it.startsWith(metadata) })
                            }
                        }
                        configurations.named("${targetName}TestLegacyClasspath") {
                            extendsFrom(configurations.getByName("${targetName}LegacyClasspath"))
                            attributes {
                                attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.LIBRARY))
                                attribute(Attribute.of("net.neoforged.distribution", String::class.java), "server")
                            }
                        }
                    } else if (neo) {
                        val stagePreloader = tasks.register<Sync>("stage${targetName.replaceFirstChar(Char::uppercase)}Preloader") {
                            from(preloadingTricks)
                            into(testDir.map { it.dir("mods") })
                        }
                        server.configure { dependsOn(stagePreloader) }
                        arguments("--tests", "erratum_test:*", "--report", "gametest-results.xml")
                    } else {
                        jvmArguments("-Dforge.enabledGameTestNamespaces=erratum_test")
                        configureForgeBootstrap(this, testDir)
                    }
                }
            }
        }
        if (!fabric && !legacyNeo) dependencies { modRuntimeOnly.add(distribution) }
    }

    with(cloche) {
        fabric("version:fabric:26.1") {
            minecraftVersion.set("26.1.2")
            loaderVersion.set("0.20.1")
            mixinPreapplication.set(false)
            includedClient()
            fabricApi(owner, "0.155.4+26.1.2")
            configureErratumGameTests(Suite.FABRIC)
        }
        forge("version:forge:20.1") {
            minecraftVersion.set("1.20.1")
            loaderVersion.set("47.4.29")
            mixinPreapplication.set(false)
            mappings { official() }
            configureErratumGameTests(Suite.FORGE)
        }
        for (row in versions.filter { it.target in setOf("21.0", "26.1", "26.3") }) {
            neoforge("version:neoforge:${row.target}") {
                minecraftVersion.set(row.game)
                loaderVersion.set(requireNotNull(row.neoForge))
                mixinPreapplication.set(false)
                if (row.javaRelease < 25) mappings { official() }
                configureErratumGameTests(if (row.game == "1.21.1") Suite.NEO_LEGACY else Suite.NEO)
            }
        }
        val rootCommon = commonTargets.getByName("common")
        targets.filter { it.name.startsWith("version:") }.forEach { it.dependsOn.remove(rootCommon) }
    }
}

private fun Project.configureForgeBootstrap(run: MinecraftRunConfiguration, testDir: Provider<Directory>) = with(run) {
    val sourceSets = project.extensions.getByType<SourceSetContainer>()
    val original = tasks.named<WriteClasspathFile>("writeVersionForge201TestLegacyClasspath")
    runTask.configure {
        val template = layout.projectDirectory.file("src/test/gametest/forge/empty.snbt")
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
        classpath.from(sourceSets.named("versionForge201Test").map { set ->
            set.runtimeClasspath.filter { it.name.startsWith("fmlloader-") }
        })
        separator.set(original.flatMap { it.separator })
        this.output.set(layout.buildDirectory.file("gametest-fixtures/forge-bootstrap-classpath.txt"))
    }
    prop("legacyClassPath.file", aligned.flatMap { it.output }.map { it.asFile.absolutePath })
    runTask.configure { dependsOn(aligned) }
}
