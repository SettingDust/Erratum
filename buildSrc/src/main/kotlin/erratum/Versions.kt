package erratum

import cloche.standard.variantsOf
import settingdust.erratum.neo.MinecraftVersion

data class Version(
    val target: String,
    val game: String,
    val javaRelease: Int,
    val neoForge: String? = null,
) {
    val family = MinecraftVersion.of(game)
    val first = family.first
    val last = family.last
}

val versions = listOf(
    Version("20.1", "1.20.1", 17),
    Version("21.0", "1.21.1", 21, "21.1.268"),
    Version("21.2", "1.21.2", 21, "21.2.1-beta"),
    Version("21.4", "1.21.4", 21, "21.4.161"),
    Version("21.6", "1.21.6", 21, "21.6.20-beta"),
    Version("21.11", "1.21.11", 21, "21.11.48"),
    Version("26.1", "26.1.2", 25, "26.1.2.130"),
    Version("26.3", "26.3", 25, "26.3.0.119"),
)

private fun minecraft(feature: String, vararg starts: String) =
    variantsOf(*starts.map { it to "minecraft/$it/$feature" }.toTypedArray())

private val adapters = minecraft("dfu", "1.20.1", "1.21") +
    minecraft("registry", "1.20.1", "1.21", "1.21.6", "1.21.11", "26.1")

private val reload = minecraft("reload", "1.20.1", "1.21.2", "1.21.4", "26.3")
private val neoReload = variantsOf("26.3" to "neoforge/26.3/reload")

fun Version.javaRoots(neo: Boolean): List<String> {
    val override = if (neo) neoReload.forVersion(game) else emptyList()
    val features = adapters.forVersion(game) + override.ifEmpty { reload.forVersion(game) }
    return listOf("src/shared/java") + features.map { "src/$it/java" }
}

// Give every distinct source implementation one stable name in the merged JAR.
fun neoGroup(root: String): String {
    val parts = root.split('/')
    if (parts[1] == "shared" || parts[3] == "dfu") return "common"
    return parts[3] + parts[2].replace(".", "_")
}
