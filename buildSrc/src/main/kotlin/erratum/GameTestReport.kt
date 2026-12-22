package erratum

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

fun verifyGameTestReport(report: File, fabric: Boolean) {
    check(report.isFile) { "Missing GameTest report: $report" }
    val document = DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(report)
    val cases = document.getElementsByTagName("testcase")
    val passed = mutableSetOf<String>()
    for (index in 0 until cases.length) {
        val test = cases.item(index) as Element
        val name = test.getAttribute("name")
        for (result in listOf("failure", "error", "skipped")) {
            check(test.getElementsByTagName(result).length == 0) {
                "GameTest $name reported $result in $report"
            }
        }
        passed.add(name)
    }

    val expected = if (fabric) {
        setOf("nested_error", "missing_field", "valid_input", "datapack_source")
            .map { "erratum_test:erratum_fabric_game_tests_$it" }
    } else {
        listOf("erratum_test:nested_error", "erratum_test:missing_field", "erratum_test:valid_input")
    }
    val missing = expected - passed
    check(missing.isEmpty()) { "Missing GameTests $missing in $report" }
}
