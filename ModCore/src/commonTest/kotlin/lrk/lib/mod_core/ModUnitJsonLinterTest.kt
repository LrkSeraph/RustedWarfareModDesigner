package lrk.lib.mod_core

import lrk.lib.mod_core.lint.JsonLintState
import lrk.lib.mod_core.lint.ModUnitJsonLinter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModUnitJsonLinterTest {
    private fun validText(): String {
        return """
            {"formatVersion":2,"uuid":"u","sections":[
              {"name":"core","properties":[
                {"key":"name","value":"tank"},{"key":"maxHp","value":"200"},
                {"key":"price","value":"100"},{"key":"mass","value":"10"},
                {"key":"radius","value":"5"}
              ]},
              {"name":"graphics","properties":[{"key":"image","value":"body.png"}]},
              {"name":"attack","properties":[
                {"key":"canAttack","value":"true"},
                {"key":"canAttackFlyingUnits","value":"true"},
                {"key":"canAttackLandUnits","value":"true"},
                {"key":"canAttackUnderwaterUnits","value":"false"}
              ]},
              {"name":"movement","properties":[{"key":"movementType","value":"LAND"}]}
            ]}
        """.trimIndent()
    }

    @Test
    fun `minimal unit is valid`() {
        val result = ModUnitJsonLinter.lint(validText())
        assertEquals(JsonLintState.OK, result.state, result.diagnostics.joinToString("\n"))
    }

    @Test
    fun `missing required section is reported`() {
        val text = """
            {"formatVersion":2,"uuid":"u","sections":[
              {"name":"core","properties":[
                {"key":"name","value":"x"},{"key":"maxHp","value":"1"},
                {"key":"price","value":"1"},{"key":"mass","value":"1"},
                {"key":"radius","value":"1"}
              ]}
            ]}
        """.trimIndent()
        val result = ModUnitJsonLinter.lint(text)
        assertTrue(result.errors.any { it.code == "L020" })
    }

    @Test
    fun `duplicate singleton is reported`() {
        val text = """
            {"formatVersion":2,"uuid":"u","sections":[
              {"name":"core","properties":[{"key":"name","value":"x"}]},
              {"name":"core","properties":[{"key":"name","value":"y"}]}
            ]}
        """.trimIndent()
        val result = ModUnitJsonLinter.lint(text)
        assertTrue(result.errors.any { it.code == "L013" })
    }

    @Test
    fun `dont_load fragment skips completeness`() {
        val text = """
            {"formatVersion":2,"uuid":"u","sections":[
              {"name":"core","properties":[{"key":"dont_load","value":"true"}]}
            ]}
        """.trimIndent()
        val result = ModUnitJsonLinter.lint(text)
        assertTrue(result.errors.none { it.code == "L020" }, result.errors.toString())
    }

    @Test
    fun `copyFrom skips completeness`() {
        val text = """
            {"formatVersion":2,"uuid":"u","sections":[
              {"name":"core","properties":[{"key":"copyFrom","value":"ROOT:units/base.ini"}]}
            ]}
        """.trimIndent()
        val result = ModUnitJsonLinter.lint(text)
        assertTrue(result.errors.none { it.code == "L020" }, result.errors.toString())
    }

    @Test
    fun `unknown fields are warnings not failures`() {
        val text = """
            {"formatVersion":2,"uuid":"u","future":1,"sections":[]}
        """.trimIndent()
        val result = ModUnitJsonLinter.lint(text)
        assertTrue(result.diagnostics.any { it.code == "L005" })
        assertTrue(result.diagnostics.filter { it.code == "L005" }.all { it.severity.name == "WARNING" })
    }
}
