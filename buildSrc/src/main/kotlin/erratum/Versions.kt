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

internal data class JavaSources(val root: String, val group: String, val files: List<String>)

private fun minecraft(group: String, files: List<String>, vararg starts: String) =
    variantsOf(*starts.map { start ->
        val name = if (group == "common") group else group + start.replace('.', '_')
        start to JavaSources("src/minecraft/$start/java", name, files)
    }.toTypedArray())

private val shared = JavaSources("src/shared/java", "common", listOf("**/*.java"))
private val adapters = minecraft("common", listOf("**/ListMixin.java", "**/ListIndex.java"), "1.20.1", "1.21") +
    minecraft("registry", listOf("**/RegistryDataLoaderMixin.java"), "1.20.1", "1.21", "1.21.6", "1.21.11", "26.1")
private val reloadFiles = listOf("**/JsonReloadMixin.java")
private val reload = minecraft("reload", reloadFiles, "1.20.1", "1.21.2", "1.21.4", "26.3")
private val neoReload = variantsOf("26.3" to JavaSources("src/neoforge/26.3/java", "reload26_3", reloadFiles))

internal fun Version.javaSources(neo: Boolean): List<JavaSources> {
    val override = if (neo) neoReload.forVersion(game) else emptyList()
    return listOf(shared) + adapters.forVersion(game) + override.ifEmpty { reload.forVersion(game) }
}
