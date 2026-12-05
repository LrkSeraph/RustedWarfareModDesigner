package lrk.lib.mod_core.model

/**
 * Session-stable section identity.
 *
 * It is deliberately not persisted: JSON arrays preserve order and duplicate
 * section names, so a loaded document gets fresh IDs. Any edit keeps the IDs of
 * untouched sections and allocates a new one for an inserted section.
 */
@JvmInline
value class SectionId(val value: Long) {
    override fun toString(): String = "s$value"
}

/** Session-stable property identity; see [SectionId]. */
@JvmInline
value class PropertyId(val value: Long) {
    override fun toString(): String = "p$value"
}
