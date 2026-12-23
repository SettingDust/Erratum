package erratum

import earth.terrarium.cloche.tasks.GenerateForgeModsToml
import org.gradle.api.Project
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.*

internal const val iconDirectory = "assets/erratum"
internal const val fabricIcon = "erratum-64.png"
internal const val forgeIcon = "erratum-512.png"

fun Project.configureErratumPackaging() {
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
                license="Apache-2.0"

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
        from("LICENSE") { into("META-INF") }
        from(fabricIcon) { into(iconDirectory) }
    }

    tasks.named<Jar>("finalSourcesJar") {
        from("LICENSE") { into("META-INF") }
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
}
