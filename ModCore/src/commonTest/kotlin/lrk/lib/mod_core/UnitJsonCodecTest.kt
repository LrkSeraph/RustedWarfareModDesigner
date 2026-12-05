package lrk.lib.mod_core

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection
import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class UnitJsonCodecTest {
    private val document = UnitDocument(
        sections = listOf(
            UnitSection(
                id = SectionId(1),
                name = "core",
                properties = listOf(
                    UnitProperty(PropertyId(1), "name", "tank"),
                    UnitProperty(PropertyId(2), "price", "100, gold=5"),
                ),
            ),
            UnitSection(
                id = SectionId(2),
                name = "core",
                properties = listOf(UnitProperty(PropertyId(3), "name", "duplicate-section")),
            ),
        ),
    )

    @Test
    fun `round trips sections duplicates and raw values`() {
        val encoded = UnitJsonCodec.encode(UnitId("unit-1"), document)
        val decoded = assertIs<UnitDecodeResult.Success>(UnitJsonCodec.decode(encoded))
        assertEquals("unit-1", decoded.unit.id.value)
        assertTrue(decoded.unit.document.contentEquals(document))
        assertEquals(2, decoded.unit.document.sections.count { it.name == "core" })
        assertEquals("100, gold=5", decoded.unit.document.sections.first().properties[1].value)
    }

    @Test
    fun `preserves unknown fields at every level and reports them`() {
        val text = """
            {
              "formatVersion": 2,
              "uuid": "u",
              "sections": [
                {
                  "name": "core",
                  "futureSection": true,
                  "properties": [
                    {"key": "name", "value": "tank", "futureProperty": 7}
                  ]
                }
              ],
              "futureRoot": {"a": 1}
            }
        """.trimIndent()

        val decoded = assertIs<UnitDecodeResult.Success>(UnitJsonCodec.decode(text))
        assertTrue(decoded.issues.all { it.code == "L005" })
        assertEquals(3, decoded.issues.size)
        assertEquals(setOf("futureRoot"), decoded.unit.document.extras.keys)
        assertEquals(setOf("futureSection"), decoded.unit.document.sections.single().extras.keys)
        assertEquals(
            setOf("futureProperty"),
            decoded.unit.document.sections.single().properties.single().extras.keys,
        )

        val reencoded = UnitJsonCodec.encode(decoded.unit.id, decoded.unit.document)
        val root = kotlinx.serialization.json.Json.parseToJsonElement(reencoded).jsonObject
        assertEquals(1, root["futureRoot"]!!.jsonObject["a"]!!.jsonPrimitive.int)
    }

    @Test
    fun `rejects old v1 and missing fields`() {
        val v1 = """{"format":"rustedwarfare-unit","formatVersion":1,"uuid":"u","sections":[]}"""
        val v1Result = assertIs<UnitDecodeResult.Failure>(UnitJsonCodec.decode(v1))
        assertTrue(v1Result.issues.any { it.code == "L007" })

        val missingUuid = """{"formatVersion":2,"sections":[]}"""
        val missing = assertIs<UnitDecodeResult.Failure>(UnitJsonCodec.decode(missingUuid))
        assertTrue(missing.issues.any { it.code == "L006" })
    }

    @Test
    fun `decoded node ids are unique`() {
        val text = UnitJsonCodec.encode(UnitId("u"), document)
        val decoded = assertIs<UnitDecodeResult.Success>(UnitJsonCodec.decode(text))
        val sectionIds = decoded.unit.document.sections.map { it.id }
        val propertyIds = decoded.unit.document.sections.flatMap { section -> section.properties.map { it.id } }
        assertEquals(sectionIds.size, sectionIds.toSet().size)
        assertEquals(propertyIds.size, propertyIds.toSet().size)
    }
}
