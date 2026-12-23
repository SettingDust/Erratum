package erratum

import earth.terrarium.cloche.api.target.FabricTarget
import earth.terrarium.cloche.api.target.NeoforgeTarget
import earth.terrarium.cloche.api.target.MinecraftTarget
import org.gradle.api.Project
import org.gradle.api.tasks.Sync
import org.gradle.kotlin.dsl.register

private val declaration = Regex("""^(\s*(?:package|import)\s+(?:static\s+)?)settingdust\.erratum(?=\.|;)""")
private val mixin = Regex("""^\s*@(?:org\.spongepowered\.asm\.mixin\.)?Mixin(?=\s|\(|$)""")

internal fun platformLine(line: String, prefix: String, suffix: String, families: String): String {
    val match = declaration.find(line)
    if (match != null) {
        val rest = line.substring(match.value.length)
        val group = if (rest.startsWith(".mixin.") || rest.startsWith(".mixin;")) {
            rest.replaceFirst(".mixin", ".mixin$suffix")
        } else rest
        return match.groupValues[1] + prefix + group
    }
    if (families.isNotEmpty() && mixin.containsMatchIn(line)) {
        return "@$prefix.RequiresMinecraft({$families}) $line"
    }
    return line
}

fun Project.configurePlatformSources(target: MinecraftTarget, row: Version) = with(target) {
    val neo = target is NeoforgeTarget
    val sources = row.javaSources(neo)
    if (target is FabricTarget) {
        // Later versions can reuse a single file from an older source directory.
        val selected = sources.map { fileTree(it.root) { include(it.files) } }
        sourceSet.java.srcDirs(sources.map { it.root }.distinct())
        sourceSet.java.exclude { entry -> !entry.isDirectory && selected.none { it.contains(entry.file) } }
        // Fabric Loader selects a nested member using its own Minecraft predicate.
        mixins.from(file("src/shared/resources/erratum.mixins.json"))
        return@with
    }

    // Isolate loader namespaces and version-specific Mixins in the merged archive.
    val platform = if (neo) "neo" else "forge"
    val prefix = "settingdust.erratum.$platform"
    val generated = tasks.register<Sync>("prepare${sourceSet.name.replaceFirstChar { it.uppercase() }}Sources") {
        into(layout.buildDirectory.dir("generated/platform/${sourceSet.name}"))
        inputs.property("namespace", prefix)
        for (source in sources) {
            val suffix = if (neo) ".${source.group}" else ""
            val families = versions.filter { it.neoForge != null && source in it.javaSources(true) }
                .joinToString { "$prefix.MinecraftVersion.${it.family.name}" }
            inputs.property("scope.${source.group}.${source.root}", "$suffix:$families")
            from(source.root) {
                include(source.files)
                filter { line: String -> platformLine(line, prefix, suffix, if (neo) families else "") }
                eachFile {
                    path = path.replace("settingdust/erratum/", "settingdust/erratum/$platform/")
                        .replace("/mixin/", "/mixin${suffix.replace('.', '/')}/")
                }
            }
        }
    }
    sourceSet.java.srcDir(generated)
    if (neo) {
        for (group in sources.map { it.group }.distinct()) {
            val suffix = if (group == "common") "" else ".$group"
            mixins.from(file("src/neoforge/common/resources/erratum.neo$suffix.mixins.json"))
        }
    } else mixins.from(file("src/forge/common/resources/erratum.forge.mixins.json"))
}
