package lrk.lib.mod_core.model

/**
 * One entry in [ModProject.entries].
 *
 * A unit keeps its identity independent of the map key (its path). Renaming a
 * unit only changes the key, so open unit documents and their editor state do not
 * need to be migrated.
 */
sealed interface ProjectEntry {
    /** A successfully parsed unit document. */
    data class Unit(val id: UnitId, val document: UnitDocument) : ProjectEntry

    /**
     * A file below `units/` that could not be loaded. It stays visible in the
     * tree and can be opened as raw text instead of disappearing silently.
     */
    data class UnloadedUnit(val issue: ProjectIssue) : ProjectEntry

    /** Any other project file (text, image, audio, binary, README, mod-info...). */
    data object File : ProjectEntry
}

/** A unit entry together with the path it currently occupies. */
data class UnitAtPath(val path: ProjectPath, val unit: ProjectEntry.Unit) {
    val id: UnitId
        get() = unit.id

    val document: UnitDocument
        get() = unit.document

    val displayName: String
        get() = document.displayName(id)
}
