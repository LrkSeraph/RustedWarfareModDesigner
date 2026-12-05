package lrk.lib.mod_core

import lrk.lib.mod_core.edit.UnitDocumentEditor
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnitDocumentEditorTest {
    @Test
    fun `adding sections and properties keeps stable unique ids`() {
        val original = UnitDocument.EMPTY
        val first = UnitDocumentEditor.addSection(original, "core")
        val second = UnitDocumentEditor.addSection(first, "graphics")
        assertTrue(first.sections.single().id != second.sections[1].id)

        val withProperty = UnitDocumentEditor.addProperty(second, second.sections[1].id)
        val property = withProperty.sections[1].properties.single()
        assertEquals("", property.key)

        val renamed = UnitDocumentEditor.setPropertyKey(
            withProperty,
            second.sections[1].id,
            property.id,
            "image",
        )
        assertEquals("image", renamed.sections[1].properties.single().key)
        assertEquals(property.id, renamed.sections[1].properties.single().id)
        assertEquals(second.sections[1].id, renamed.sections[1].id)
    }

    @Test
    fun `property ids stay unique across sections`() {
        var document = UnitDocument(
            sections = listOf(
                UnitSection(lrk.lib.mod_core.model.SectionId(1), "a"),
                UnitSection(lrk.lib.mod_core.model.SectionId(2), "b"),
            ),
        )
        document = UnitDocumentEditor.addProperty(document, document.sections[0].id)
        document = UnitDocumentEditor.addProperty(document, document.sections[1].id)
        val ids = document.sections.flatMap { it.properties.map { property -> property.id } }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `removing a section preserves the rest`() {
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u")
        val target = unit.document.sections.first()
        val updated = UnitDocumentEditor.removeSection(unit.document, target.id)
        assertEquals(unit.document.sections.size - 1, updated.sections.size)
        assertTrue(updated.sections.none { it.id == target.id })
    }
}
