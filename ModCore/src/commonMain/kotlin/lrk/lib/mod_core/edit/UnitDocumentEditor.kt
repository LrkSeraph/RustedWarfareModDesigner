package lrk.lib.mod_core.edit

import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection

/**
 * Pure node-level edits for [UnitDocument].
 *
 * Every function returns a new document and keeps the ids of untouched sections
 * and properties. Newly inserted nodes receive ids that are unique inside the
 * document. Ids are session-stable and are not written to JSON.
 */
object UnitDocumentEditor {
    fun addSection(document: UnitDocument, name: String): UnitDocument {
        val section = UnitSection(
            id = document.nextSectionId(),
            name = name,
            properties = emptyList(),
        )
        return document.copy(sections = document.sections + section)
    }

    fun removeSection(document: UnitDocument, sectionId: SectionId): UnitDocument {
        return document.copy(sections = document.sections.filterNot { it.id == sectionId })
    }

    fun setSectionName(
        document: UnitDocument,
        sectionId: SectionId,
        name: String,
    ): UnitDocument {
        return document.updateSection(sectionId) { it.copy(name = name) }
    }

    fun addProperty(document: UnitDocument, sectionId: SectionId): UnitDocument {
        val property = UnitProperty(
            id = document.nextPropertyId(),
            key = "",
            value = "",
        )
        return document.updateSection(sectionId) {
            it.copy(properties = it.properties + property)
        }
    }

    fun removeProperty(
        document: UnitDocument,
        sectionId: SectionId,
        propertyId: PropertyId,
    ): UnitDocument {
        return document.updateSection(sectionId) {
            it.copy(properties = it.properties.filterNot { property -> property.id == propertyId })
        }
    }

    fun setPropertyKey(
        document: UnitDocument,
        sectionId: SectionId,
        propertyId: PropertyId,
        key: String,
    ): UnitDocument {
        return document.updateProperty(sectionId, propertyId) { it.copy(key = key) }
    }

    fun setPropertyValue(
        document: UnitDocument,
        sectionId: SectionId,
        propertyId: PropertyId,
        value: String,
    ): UnitDocument {
        return document.updateProperty(sectionId, propertyId) { it.copy(value = value) }
    }

    /** Replaces a section in place; returns the same document when the id is absent. */
    fun replaceSection(document: UnitDocument, section: UnitSection): UnitDocument {
        return document.updateSection(section.id) { section }
    }

    /** Replaces a property in place; returns the same document when the id is absent. */
    fun replaceProperty(
        document: UnitDocument,
        sectionId: SectionId,
        property: UnitProperty,
    ): UnitDocument {
        return document.updateProperty(sectionId, property.id) { property }
    }

    private fun UnitDocument.updateSection(
        sectionId: SectionId,
        transform: (UnitSection) -> UnitSection,
    ): UnitDocument {
        var changed = false
        val updated = sections.map { section ->
            if (section.id == sectionId) {
                changed = true
                transform(section)
            } else {
                section
            }
        }
        return if (changed) copy(sections = updated) else this
    }

    private fun UnitDocument.updateProperty(
        sectionId: SectionId,
        propertyId: PropertyId,
        transform: (UnitProperty) -> UnitProperty,
    ): UnitDocument {
        return updateSection(sectionId) { section ->
            var changed = false
            val updated = section.properties.map { property ->
                if (property.id == propertyId) {
                    changed = true
                    transform(property)
                } else {
                    property
                }
            }
            if (changed) section.copy(properties = updated) else section
        }
    }
}
