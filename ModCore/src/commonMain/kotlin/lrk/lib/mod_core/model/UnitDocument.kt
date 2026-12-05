package lrk.lib.mod_core.model

import kotlinx.serialization.json.JsonElement

/**
 * Content of one unit file.
 *
 * Sections and properties are ordered lists because the INI format allows
 * duplicate section names, duplicate keys and unknown content. Values remain raw
 * strings; no comma splitting, number parsing or boolean conversion happens here.
 *
 * [extras] preserves unknown JSON fields so a file written by a newer tool can be
 * read, diagnosed and written back without silently losing data.
 */
data class UnitDocument(
    val sections: List<UnitSection> = emptyList(),
    val extras: Map<String, JsonElement> = emptyMap(),
) {
    val propertyCount: Int
        get() = sections.sumOf { it.properties.size }

    fun isEmpty(): Boolean = sections.isEmpty()

    fun isNotEmpty(): Boolean = sections.isNotEmpty()

    fun section(name: String): UnitSection? = sections.firstOrNull { it.name == name }

    fun section(id: SectionId): UnitSection? = sections.firstOrNull { it.id == id }

    fun property(id: PropertyId): UnitProperty? {
        return sections.firstNotNullOfOrNull { section ->
            section.properties.firstOrNull { it.id == id }
        }
    }

    /** First value of [key] in the first section named [sectionName]. */
    fun firstValue(sectionName: String, key: String): String? {
        return section(sectionName)?.property(key)?.value
    }

    /**
     * Display name from `[core] name`, falling back to [id].
     *
     * The unit id lives outside the document, so callers pass it in.
     */
    fun displayName(id: UnitId): String {
        return firstValue("core", "name")?.takeIf { it.isNotBlank() } ?: id.value
    }

    /** Compares semantic content, ignoring session node ids and unknown extras. */
    fun contentEquals(other: UnitDocument): Boolean {
        if (extras != other.extras || sections.size != other.sections.size) return false
        return sections.indices.all { index ->
            val left = sections[index]
            val right = other.sections[index]
            left.name == right.name &&
                left.extras == right.extras &&
                left.properties.size == right.properties.size &&
                left.properties.indices.all { propertyIndex ->
                    val leftProperty = left.properties[propertyIndex]
                    val rightProperty = right.properties[propertyIndex]
                    leftProperty.key == rightProperty.key &&
                        leftProperty.value == rightProperty.value &&
                        leftProperty.extras == rightProperty.extras
                }
        }
    }

    /**
     * Drops completely blank property rows.
     *
     * The GUI allows an empty "new property" row; persisting it would write an
     * invalid INI key. The session normalizes dirty units before saving, matching
     * the old editor behavior. A row with a value but no key is not fully blank and
     * is kept for the linter to report.
     */
    fun withoutBlankProperties(): UnitDocument {
        var changed = false
        val updated = sections.map { section ->
            val properties = section.properties.filterNot { it.isBlank }
            if (properties.size == section.properties.size) {
                section
            } else {
                changed = true
                section.copy(properties = properties)
            }
        }
        return if (changed) copy(sections = updated) else this
    }

    fun nextSectionId(): SectionId {
        val max = sections.maxOfOrNull { it.id.value } ?: 0L
        return SectionId(max + 1L)
    }

    fun nextPropertyId(): PropertyId {
        val max = sections
            .flatMap { it.properties }
            .maxOfOrNull { it.id.value }
            ?: 0L
        return PropertyId(max + 1L)
    }

    companion object {
        val EMPTY = UnitDocument()
    }
}

data class UnitSection(
    val id: SectionId,
    val name: String,
    val properties: List<UnitProperty> = emptyList(),
    val extras: Map<String, JsonElement> = emptyMap(),
) {
    fun property(key: String): UnitProperty? = properties.firstOrNull { it.key == key }

    fun property(id: PropertyId): UnitProperty? = properties.firstOrNull { it.id == id }

    fun values(key: String): List<String> = properties.filter { it.key == key }.map { it.value }
}

data class UnitProperty(
    val id: PropertyId,
    val key: String,
    val value: String,
    val extras: Map<String, JsonElement> = emptyMap(),
) {
    val isBlank: Boolean
        get() = key.isBlank() && value.isBlank()
}
