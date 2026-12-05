package lrk.lib.mod_core.model

import lrk.lib.mod_core.model.ProjectIssueCodes.DUPLICATE_PATH
import lrk.lib.mod_core.model.ProjectIssueCodes.DUPLICATE_UUID
import lrk.lib.mod_core.model.ProjectIssueCodes.UNSAFE_UNIT_PATH

data class ProjectBuildResult(
    val project: ModProject,
    val issues: List<ProjectIssue>,
)

/**
 * Validating builder for [ModProject].
 *
 * The builder enforces unique paths (case-insensitive), unique unit ids and unit
 * paths below `units/`. Rejected entries produce issues instead of throwing, so a
 * loader can keep every other file.
 */
class ProjectBuilder(
    private var info: ModInfo = ModInfo(),
) {
    private val entries = LinkedHashMap<ProjectPath, ProjectEntry>()
    private val emptyDirectories = LinkedHashSet<ProjectPath>()
    private val pathKeys = LinkedHashMap<String, ProjectPath>()
    private val unitIds = LinkedHashMap<UnitId, ProjectPath>()
    private val issues = mutableListOf<ProjectIssue>()

    fun setInfo(info: ModInfo): ProjectBuilder {
        this.info = info
        return this
    }

    fun addIssue(issue: ProjectIssue): ProjectBuilder {
        issues += issue
        return this
    }

    fun containsPath(path: ProjectPath): Boolean = pathKeys.containsKey(keyOf(path))

    fun unitPathFor(id: UnitId): ProjectPath? = unitIds[id]

    fun addUnit(path: ProjectPath, id: UnitId, document: UnitDocument): Boolean {
        if (!path.isUnitJsonPath()) {
            issues += ProjectIssue(
                UNSAFE_UNIT_PATH,
                ProjectIssueSeverity.ERROR,
                path.value,
                "unit path must be below units/ and end with .json",
            )
            return false
        }
        if (!registerPath(path)) return false
        if (unitIds.containsKey(id)) {
            pathKeys.remove(keyOf(path))
            issues += ProjectIssue(
                DUPLICATE_UUID,
                ProjectIssueSeverity.ERROR,
                path.value,
                "duplicate unit uuid: ${id.value} (already at ${unitIds.getValue(id).value})",
            )
            return false
        }
        entries[path] = ProjectEntry.Unit(id, document)
        unitIds[id] = path
        return true
    }

    fun addUnloadedUnit(path: ProjectPath, issue: ProjectIssue): Boolean {
        if (!path.isUnitJsonPath()) {
            issues += ProjectIssue(
                UNSAFE_UNIT_PATH,
                ProjectIssueSeverity.ERROR,
                path.value,
                "unit path must be below units/ and end with .json",
            )
            return false
        }
        if (!registerPath(path)) return false
        entries[path] = ProjectEntry.UnloadedUnit(issue)
        return true
    }

    fun addFile(path: ProjectPath): Boolean {
        if (path.isRoot) return false
        if (path.isUnitJsonPath()) {
            issues += ProjectIssue(
                UNSAFE_UNIT_PATH,
                ProjectIssueSeverity.ERROR,
                path.value,
                "unit JSON files must be added as units or unloaded units",
            )
            return false
        }
        if (!registerPath(path)) return false
        entries[path] = ProjectEntry.File
        return true
    }

    fun addEmptyDirectory(path: ProjectPath): Boolean {
        if (path.isRoot) return false
        if (path in entries) return false
        emptyDirectories += path
        return true
    }

    fun build(): ProjectBuildResult {
        val sorted = entries.entries
            .sortedBy { it.key }
            .associateTo(LinkedHashMap()) { it.key to it.value }
        return ProjectBuildResult(
            project = ModProject(
                info = info,
                entries = sorted,
                emptyDirectories = emptyDirectories.sorted().toSet(),
            ),
            issues = issues.toList(),
        )
    }

    private fun registerPath(path: ProjectPath): Boolean {
        val key = keyOf(path)
        val existing = pathKeys[key]
        if (existing != null) {
            issues += ProjectIssue(
                DUPLICATE_PATH,
                ProjectIssueSeverity.ERROR,
                path.value,
                "duplicate project path (case-insensitive): ${existing.value}",
            )
            return false
        }
        pathKeys[key] = path
        return true
    }

    private fun keyOf(path: ProjectPath): String = path.value.lowercase()
}
