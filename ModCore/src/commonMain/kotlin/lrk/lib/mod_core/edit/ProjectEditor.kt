package lrk.lib.mod_core.edit

import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectIssueCodes
import lrk.lib.mod_core.model.ProjectIssueSeverity
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.model.isUnitJsonPath

/** Commands that can be reduced against a [ModProject]. */
sealed interface ProjectCommand {
    data class ReplaceInfo(val info: ModInfo) : ProjectCommand
    data class ReplaceUnitDocument(val unitId: UnitId, val document: UnitDocument) : ProjectCommand
    data class AddUnit(
        val path: ProjectPath,
        val unitId: UnitId,
        val document: UnitDocument,
    ) : ProjectCommand

    data class AddFile(val path: ProjectPath) : ProjectCommand
    data class AddUnloadedUnit(val path: ProjectPath, val issue: ProjectIssue) : ProjectCommand
    data class RenamePath(val from: ProjectPath, val to: ProjectPath) : ProjectCommand
    data class RemovePath(val path: ProjectPath) : ProjectCommand
    data class AddEmptyDirectory(val path: ProjectPath) : ProjectCommand
    data class RemoveEmptyDirectory(val path: ProjectPath) : ProjectCommand
}

data class ProjectEditResult(
    val project: ModProject,
    val changed: Boolean,
    val issue: ProjectIssue? = null,
)

/**
 * Pure reducer for project-level edits.
 *
 * It never touches the filesystem. Callers (the GUI session or JVM IO layer) apply
 * disk moves/backups first and only then commit the returned snapshot, so a failed
 * file operation cannot leave a half-updated model.
 */
object ProjectEditor {
    fun apply(project: ModProject, command: ProjectCommand): ProjectEditResult {
        return when (command) {
            is ProjectCommand.ReplaceInfo -> replaceInfo(project, command.info)
            is ProjectCommand.ReplaceUnitDocument -> replaceUnit(project, command)
            is ProjectCommand.AddUnit -> addUnit(project, command)
            is ProjectCommand.AddFile -> addFile(project, command.path)
            is ProjectCommand.AddUnloadedUnit -> addUnloadedUnit(project, command)
            is ProjectCommand.RenamePath -> rename(project, command.from, command.to)
            is ProjectCommand.RemovePath -> remove(project, command.path)
            is ProjectCommand.AddEmptyDirectory -> addEmptyDirectory(project, command.path)
            is ProjectCommand.RemoveEmptyDirectory -> removeEmptyDirectory(project, command.path)
        }
    }

    private fun replaceInfo(project: ModProject, info: ModInfo): ProjectEditResult {
        if (project.info == info) return ProjectEditResult(project, changed = false)
        return ProjectEditResult(project.copy(info = info), changed = true)
    }

    private fun replaceUnit(
        project: ModProject,
        command: ProjectCommand.ReplaceUnitDocument,
    ): ProjectEditResult {
        val at = project.unitById[command.unitId]
        val entry = at?.let { project.entries[it.path] }
        if (at == null || entry !is ProjectEntry.Unit) {
            return failure(
                project,
                ProjectIssueCodes.NOT_A_UNIT,
                command.unitId.value,
                "unit is not loaded: ${command.unitId.value}",
            )
        }
        if (entry.document == command.document) {
            return ProjectEditResult(project, changed = false)
        }
        return ProjectEditResult(
            project.withEntry(at.path, entry.copy(document = command.document)),
            changed = true,
        )
    }

    private fun addUnit(
        project: ModProject,
        command: ProjectCommand.AddUnit,
    ): ProjectEditResult {
        if (!command.path.isUnitJsonPath()) {
            return failure(
                project,
                ProjectIssueCodes.UNSAFE_UNIT_PATH,
                command.path.value,
                "unit path must be below units/ and end with .json",
            )
        }
        if (conflicts(project, command.path)) {
            return pathConflict(project, command.path)
        }
        if (project.unitById.containsKey(command.unitId)) {
            return failure(
                project,
                ProjectIssueCodes.DUPLICATE_UUID,
                command.path.value,
                "duplicate unit uuid: ${command.unitId.value}",
            )
        }
        return ProjectEditResult(
            project.withEntry(
                command.path,
                ProjectEntry.Unit(command.unitId, command.document),
            ),
            changed = true,
        )
    }

    private fun addFile(project: ModProject, path: ProjectPath): ProjectEditResult {
        if (path.isRoot) {
            return failure(project, ProjectIssueCodes.INVALID_COMMAND, "", "file path must not be the root")
        }
        if (path.isUnitJsonPath()) {
            return failure(
                project,
                ProjectIssueCodes.PATH_TYPE_MISMATCH,
                path.value,
                "unit JSON files must be added as units",
            )
        }
        if (conflicts(project, path)) return pathConflict(project, path)
        return ProjectEditResult(
            project.withEntry(path, ProjectEntry.File),
            changed = true,
        )
    }

    private fun addUnloadedUnit(
        project: ModProject,
        command: ProjectCommand.AddUnloadedUnit,
    ): ProjectEditResult {
        if (!command.path.isUnitJsonPath()) {
            return failure(
                project,
                ProjectIssueCodes.UNSAFE_UNIT_PATH,
                command.path.value,
                "unit path must be below units/ and end with .json",
            )
        }
        if (conflicts(project, command.path)) return pathConflict(project, command.path)
        return ProjectEditResult(
            project.withEntry(command.path, ProjectEntry.UnloadedUnit(command.issue)),
            changed = true,
        )
    }

    private fun rename(
        project: ModProject,
        from: ProjectPath,
        to: ProjectPath,
    ): ProjectEditResult {
        if (from.isRoot || to.isRoot) {
            return failure(project, ProjectIssueCodes.INVALID_COMMAND, to.value, "cannot rename the project root")
        }
        if (from == to) return ProjectEditResult(project, changed = false)
        if (to.startsWith(from)) {
            return failure(
                project,
                ProjectIssueCodes.PATH_CONFLICT,
                to.value,
                "target cannot be inside the source path",
            )
        }
        val fromExists = project.contains(from)
        if (!fromExists) {
            return failure(
                project,
                ProjectIssueCodes.PATH_CONFLICT,
                from.value,
                "source path does not exist",
            )
        }

        val mappedEntries = LinkedHashMap<ProjectPath, ProjectEntry>()
        val mappedKeys = mutableSetOf<String>()
        var changed = false

        project.entries.forEach { (path, entry) ->
            val newPath = if (path == from) {
                changed = true
                to
            } else if (path.startsWith(from)) {
                changed = true
                ProjectPath.parse(to.value + path.value.removePrefix(from.value))
                    ?: return failure(
                        project,
                        ProjectIssueCodes.PATH_CONFLICT,
                        path.value,
                        "renamed path is not safe",
                    )
            } else {
                path
            }

            val typeMismatch = when (entry) {
                is ProjectEntry.Unit -> !newPath.isUnitJsonPath()
                is ProjectEntry.UnloadedUnit -> !newPath.isUnitJsonPath()
                ProjectEntry.File -> newPath.isUnitJsonPath()
            }
            if (typeMismatch) {
                return failure(
                    project,
                    ProjectIssueCodes.PATH_TYPE_MISMATCH,
                    newPath.value,
                    "rename would change the entry type or move a unit outside units/",
                )
            }

            val key = newPath.value.lowercase()
            if (!mappedKeys.add(key)) {
                return pathConflict(project, newPath)
            }
            mappedEntries[newPath] = entry
        }

        val mappedDirectories = project.emptyDirectories.map { path ->
            when {
                path == from -> {
                    changed = true
                    to
                }

                path.startsWith(from) -> {
                    changed = true
                    ProjectPath.parse(to.value + path.value.removePrefix(from.value))
                        ?: return failure(
                            project,
                            ProjectIssueCodes.PATH_CONFLICT,
                            path.value,
                            "renamed directory is not safe",
                        )
                }

                else -> path
            }
        }.toSet()

        if (!changed) return ProjectEditResult(project, changed = false)
        return ProjectEditResult(
            project.copy(
                entries = mappedEntries.toList().sortedBy { it.first }.toMap(),
                emptyDirectories = mappedDirectories,
            ),
            changed = true,
        )
    }

    private fun remove(project: ModProject, path: ProjectPath): ProjectEditResult {
        if (path.isRoot) {
            return failure(project, ProjectIssueCodes.INVALID_COMMAND, "", "cannot remove the project root")
        }
        val remaining = project.entries.filterNot { (entryPath, _) -> entryPath.startsWith(path) }
        val remainingDirectories = project.emptyDirectories.filterNot { it.startsWith(path) }.toSet()
        val changed = remaining.size != project.entries.size ||
            remainingDirectories.size != project.emptyDirectories.size
        if (!changed) return ProjectEditResult(project, changed = false)
        return ProjectEditResult(
            project.copy(entries = remaining, emptyDirectories = remainingDirectories),
            changed = true,
        )
    }

    private fun addEmptyDirectory(project: ModProject, path: ProjectPath): ProjectEditResult {
        if (path.isRoot || project.contains(path)) {
            return ProjectEditResult(project, changed = false)
        }
        return ProjectEditResult(
            project.copy(emptyDirectories = project.emptyDirectories + path),
            changed = true,
        )
    }

    private fun removeEmptyDirectory(project: ModProject, path: ProjectPath): ProjectEditResult {
        if (path !in project.emptyDirectories) return ProjectEditResult(project, changed = false)
        return ProjectEditResult(
            project.copy(emptyDirectories = project.emptyDirectories - path),
            changed = true,
        )
    }

    private fun conflicts(project: ModProject, path: ProjectPath): Boolean {
        return project.entries.keys.any { it.value.equals(path.value, ignoreCase = true) } ||
            project.emptyDirectories.any { it.value.equals(path.value, ignoreCase = true) }
    }

    private fun pathConflict(project: ModProject, path: ProjectPath): ProjectEditResult {
        return failure(
            project,
            ProjectIssueCodes.PATH_CONFLICT,
            path.value,
            "path already exists: ${path.value}",
        )
    }

    private fun failure(
        project: ModProject,
        code: String,
        path: String,
        message: String,
    ): ProjectEditResult {
        return ProjectEditResult(
            project = project,
            changed = false,
            issue = ProjectIssue(code, ProjectIssueSeverity.ERROR, path, message),
        )
    }
}
