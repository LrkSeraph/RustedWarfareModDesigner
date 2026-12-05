package lrk.lib.mod_core.preview

import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection

/**
 * File-level `[core] copyFrom` merge used by preview and the visual report.
 *
 * Child sections append to the parent's section order; a child key replaces the
 * parent value in place. This mirrors the game's "child overrides parent"
 * behavior closely enough for rendering. It intentionally does not expand
 * `@copyFromSection`, templates or `${...}` expressions.
 */
object UnitDocumentMerger {
    fun merge(parent: UnitDocument, child: UnitDocument): UnitDocument {
        val sections = linkedMapOf<String, UnitSection>()
        parent.sections.forEach { section -> sections[section.name] = section }
        child.sections.forEach { section ->
            val existing = sections[section.name]
            if (existing == null) {
                sections[section.name] = section
            } else {
                val properties = linkedMapOf<String, UnitProperty>()
                existing.properties.forEach { properties[it.key] = it }
                section.properties.forEach { properties[it.key] = it }
                sections[section.name] = existing.copy(properties = properties.values.toList())
            }
        }
        return child.copy(sections = sections.values.toList())
    }
}
