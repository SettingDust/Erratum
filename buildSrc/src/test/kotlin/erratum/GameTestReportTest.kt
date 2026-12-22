package erratum

import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.file.Files

class GameTestReportTest {
    @Test fun acceptsFabricProjectCases() {
        val report = reportXml(listOf(
            Case("minecraft:always_pass"),
            Case("erratum_test:erratum_fabric_game_tests_nested_error"),
            Case("erratum_test:erratum_fabric_game_tests_missing_field"),
            Case("erratum_test:erratum_fabric_game_tests_valid_input"),
            Case("erratum_test:erratum_fabric_game_tests_datapack_source")
        ))
        verifyGameTestReport(report, fabric = true)
    }

    @Test fun acceptsNeoForgeProjectCases() {
        val report = reportXml(listOf(
            Case("erratum_test:nested_error"), Case("erratum_test:missing_field"), Case("erratum_test:valid_input")
        ))
        verifyGameTestReport(report, fabric = false)
    }

    @Test fun rejectsMissingProjectCase() {
        val report = reportXml(listOf(
            Case("erratum_test:nested_error"), Case("erratum_test:valid_input"), Case("minecraft:always_pass")
        ))
        assertThrows(IllegalStateException::class.java) { verifyGameTestReport(report, fabric = false) }
    }

    @Test fun rejectsFailureCase() {
        assertRejects("failure")
    }

    @Test fun rejectsErrorCase() {
        assertRejects("error")
    }

    @Test fun rejectsSkippedCase() {
        assertRejects("skipped")
    }

    private fun assertRejects(result: String) {
        val report = reportXml(listOf(
            Case("erratum_test:nested_error", result),
            Case("erratum_test:missing_field"),
            Case("erratum_test:valid_input")
        ))
        assertThrows(IllegalStateException::class.java) { verifyGameTestReport(report, fabric = false) }
    }

    private data class Case(val name: String, val result: String? = null)
    private fun reportXml(cases: List<Case>): java.io.File {
        val file = Files.createTempFile("gametest-report", ".xml").toFile()
        val body = cases.joinToString("") { case ->
            if (case.result == null) "<testcase name='${case.name}'/>"
            else "<testcase name='${case.name}'><${case.result}/></testcase>"
        }
        file.writeText("<testsuite><testsuite>$body</testsuite></testsuite>")
        file.deleteOnExit()
        return file
    }
}
