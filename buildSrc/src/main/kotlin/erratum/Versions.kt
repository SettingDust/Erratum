package erratum

data class Version(
    val target: String,
    val reload: String,
    val game: String,
    val javaRelease: Int,
    val neoForge: String? = null,
    val first: String = game,
    val last: String = game,
    val source: String = target,
)

val versions = listOf(
    Version("20.1", "legacy", "1.20.1", 17),
    Version("21.0", "legacy", "1.21.1", 21, "21.1.268", first = "1.21"),
    Version("21.2", "early", "1.21.2", 21, "21.2.1-beta", last = "1.21.3", source = "21.0"),
    Version("21.4", "modern", "1.21.4", 21, "21.4.161", last = "1.21.5", source = "21.0"),
    Version("21.6", "modern", "1.21.6", 21, "21.6.20-beta", last = "1.21.10"),
    Version("21.11", "modern", "1.21.11", 21, "21.11.48"),
    Version("26.1", "modern", "26.1.2", 25, "26.1.2.130", first = "26.1", last = "26.2"),
    Version("26.3", "latest", "26.3", 25, "26.3.0.119", last = "26.4", source = "26.1"),
)
