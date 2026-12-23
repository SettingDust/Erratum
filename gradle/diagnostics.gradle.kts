// Exercise each bundled DFU version without starting Minecraft.
val gameSources = extensions.getByType<SourceSetContainer>()
gameSources.matching { it.name.matches(Regex("fabric[0-9]+")) }.all {
    val game = this
    val testName = "diagnostics" + game.name.removePrefix("fabric")
    val tests = gameSources.create(testName) {
        java.srcDir("src/test/diagnostics/java")
        compileClasspath = game.output + game.compileClasspath
        runtimeClasspath = output + compileClasspath
    }
    val verify = tasks.register<JavaExec>("test" + testName.replaceFirstChar { it.uppercase() }) {
        group = "verification"
        classpath = tests.runtimeClasspath
        mainClass.set("settingdust.erratum.DiagnosticsTest")
    }
    tasks.named("check") { dependsOn(verify) }
}

val universal = tasks.named<Jar>("finalJar").flatMap { it.archiveFile }
val archiveTests = gameSources.create("archiveTests") {
    java.srcDir("src/test/archive/java")
    compileClasspath = files(universal) + gameSources.getByName("fabric201").compileClasspath
    runtimeClasspath = output + compileClasspath
}
val verifyUniversal = tasks.register<JavaExec>("verifyUniversalJar") {
    group = "verification"
    classpath = archiveTests.runtimeClasspath
    mainClass.set("settingdust.erratum.ArchiveTest")
    args(universal.get().asFile.absolutePath)
    for (row in erratum.versions.filter { it.neoForge != null }) {
        val classes = gameSources.getByName("neoforge" + row.target.replace(".", "")).java.classesDirectory
        inputs.dir(classes)
        args(row.family.name, classes.get().asFile.absolutePath)
    }
}
tasks.named("check") { dependsOn(verifyUniversal) }
