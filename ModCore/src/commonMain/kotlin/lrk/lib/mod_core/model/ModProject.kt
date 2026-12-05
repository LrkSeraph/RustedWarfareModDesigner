package lrk.lib.mod_core.model

/**
 * Immutable project snapshot.
 *
 * [entries] is the only place a project path is stored. The file tree, packaging
 * list, rename/delete operations and document tabs all derive from it. Unit
 * identity is [UnitId]; a path is only a location.
 *
 * The project root (filesystem location) is intentionally not part of this model.
 * It belongs to the JVM IO layer / GUI session. This keeps [ModProject] usable
 * from `commonMain`.
 */
data class ModProject(
    val info: ModInfo = ModInfo(),
    val entries: Map<ProjectPath, ProjectEntry> = emptyMap(),
    val emptyDirectories: Set<ProjectPath> = emptySet(),
) {
    /** Successfully loaded units in path order. */
    val units: List<UnitAtPath> = entries.entries
        .mapNotNull { (path, entry) ->
            (entry as? ProjectEntry.Unit)?.let { UnitAtPath(path, it) }
        }
        .sortedBy { it.path }

    /** Unit lookup by stable identity. */
    val unitById: Map<UnitId, UnitAtPath> = units.associateBy { it.id }

    /** Non-unit files, in path order. */
    val files: List<ProjectPath> = entries
        .filterValues { it === ProjectEntry.File }
        .keys
        .sorted()

    /** Broken unit candidates, visible in the tree, in path order. */
    val unloadedUnits: List<Pair<ProjectPath, ProjectEntry.UnloadedUnit>> = entries.entries
        .mapNotNull { (path, entry) ->
            (entry as? ProjectEntry.UnloadedUnit)?.let { path to it }
        }
        .sortedBy { it.first }

    /** Every directory implied by an entry, plus explicitly registered empty directories. */
    val directories: Set<ProjectPath> = buildSet {
        entries.keys.forEach { path ->
            var parent = path.parent
            while (parent != null && !parent.isRoot) {
                add(parent)
                parent = parent.parent
            }
        }
        addAll(emptyDirectories)
    }

    fun isEmpty(): Boolean = entries.isEmpty() && info.isEmpty()

    fun isNotEmpty(): Boolean = !isEmpty()

    fun entry(path: ProjectPath): ProjectEntry? = entries[path]

    fun unit(path: ProjectPath): ProjectEntry.Unit? = entries[path] as? ProjectEntry.Unit

    fun unitAt(path: ProjectPath): UnitAtPath? {
        val unit = unit(path) ?: return null
        return UnitAtPath(path, unit)
    }

    fun unit(id: UnitId): UnitAtPath? = unitById[id]

    fun contains(path: ProjectPath): Boolean {
        return entries.containsKey(path) || emptyDirectories.contains(path) || directories.contains(path)
    }

    fun withEntry(path: ProjectPath, entry: ProjectEntry): ModProject {
        val updated = LinkedHashMap(entries)
        updated[path] = entry
        return copy(entries = updated)
    }

    fun withoutEntry(path: ProjectPath): ModProject {
        val updated = LinkedHashMap(entries)
        updated.remove(path)
        return copy(entries = updated)
    }

    fun withInfo(info: ModInfo): ModProject = copy(info = info)

    companion object {
        val EMPTY: ModProject get() = ModProject()
    }
}
