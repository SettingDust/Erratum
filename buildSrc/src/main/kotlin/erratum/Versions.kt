package erratum

import cloche.standard.variantsOf

data class Version(
    val target: String,
    val game: String,
    val javaRelease: Int,
    val neoForge: String? = null,
    val first: String = game,
    val last: String = game,
)

val versions = listOf(
    Version("20.1", "1.20.1", 17),
    Version("21.0", "1.21.1", 21, "21.1.268", first = "1.21"),
    Version("21.2", "1.21.2", 21, "21.2.1-beta", last = "1.21.3"),
    Version("21.4", "1.21.4", 21, "21.4.161", last = "1.21.5"),
    Version("21.6", "1.21.6", 21, "21.6.20-beta", last = "1.21.10"),
    Version("21.11", "1.21.11", 21, "21.11.48"),
    Version("26.1", "26.1.2", 25, "26.1.2.130", first = "26.1", last = "26.2"),
    Version("26.3", "26.3", 25, "26.3.0.119", last = "26.4"),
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
