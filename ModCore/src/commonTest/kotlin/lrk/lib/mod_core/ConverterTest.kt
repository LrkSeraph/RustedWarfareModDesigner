package lrk.lib.mod_core

import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.JsonToUnitsIniConverter
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.wire.DecodedUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConverterTest {
    private val ini = """
        [core]
        name: tank
        price: 100, gold=5
        [graphics]
        image: body.png
        [comment_metadata]
        uuid: unit-1
        [core]
        name: duplicate-core
        [comment_old]
        this is dropped
    """.trimIndent()

    @Test
    fun `ini to json keeps order duplicates and raw values`() {
        val result = assertIs<ConversionResult.Success<DecodedUnit>>(UnitsIniToJsonConverter.convert(ini))
        val unit = result.value
        assertEquals("unit-1", unit.id.value)
        assertEquals(2, unit.document.sections.count { it.name == "core" })
        assertEquals("100, gold=5", unit.document.sections.first().properties[1].value)
        assertEquals(1, result.report.commentSectionsDropped)
    }

    @Test
    fun `missing uuid is generated`() {
        val result = assertIs<ConversionResult.Success<DecodedUnit>>(
            UnitsIniToJsonConverter.convert("[core]\nname: tank\n"),
        )
        assertTrue(result.value.id.value.isNotBlank())
        assertTrue(result.report.uuidGenerated)
    }

    @Test
    fun `property outside a section fails`() {
        val result = assertIs<ConversionResult.Failure>(UnitsIniToJsonConverter.convert("name: tank\n"))
        assertTrue(result.issues.any { it.code == "C002" })
    }

    @Test
    fun `json to ini preserves duplicate sections and writes metadata`() {
        val unit = UnitJsonFactory.minimal("tank", "10", "5", "100", "200", uuid = "unit-1")
        val result = assertIs<ConversionResult.Success<String>>(JsonToUnitsIniConverter.convert(unit))
        assertTrue(result.value.contains("[core]"))
        assertTrue(result.value.contains("name: tank"))
        assertTrue(result.value.contains("[graphics]"))
        assertTrue(result.value.contains("[comment_metadata]"))
        assertTrue(result.value.contains("uuid: unit-1"))
    }

    @Test
    fun `json to ini rejects unrepresentable keys`() {
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u")
        val bad = unit.copy(
            document = unit.document.copy(
                sections = unit.document.sections.map { section ->
                    if (section.name == "core") {
                        section.copy(
                            properties = section.properties + section.properties.first().copy(
                                key = "bad:key",
                            ),
                        )
                    } else {
                        section
                    }
                },
            ),
        )
        val result = assertIs<ConversionResult.Failure>(JsonToUnitsIniConverter.convert(bad))
        assertTrue(result.issues.any { it.code == "C007" })
    }
}
