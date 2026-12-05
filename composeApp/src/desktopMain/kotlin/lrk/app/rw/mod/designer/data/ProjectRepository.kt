package lrk.app.rw.mod.designer.data

import lrk.app.rw.mod.designer.model.NewProjectRequest
import lrk.lib.mod_core.importer.ExistingModImportResult
import lrk.lib.mod_core.io.LoadedProject
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Path

data class ProjectValidation(
    val usable: Boolean,
    val reason: String? = null,
)

/**
 * Data-layer boundary for project persistence.
 *
 * `composeApp` ViewModels depend on this interface, not on ModCore's JVM classes
 * directly. The GUI can be tested with an in-memory fake repository.
 */
interface ProjectRepository {
    suspend fun load(projectPath: String): LoadedProject

    suspend fun createProject(request: NewProjectRequest): LoadedProject

    suspend fun writeUnit(root: Path, path: ProjectPath, unit: ProjectEntry.Unit)

    suspend fun writeModInfo(root: Path, info: ModInfo)

    suspend fun writeText(root: Path, path: ProjectPath, content: String)

    suspend fun readText(root: Path, path: ProjectPath): String

    suspend fun move(root: Path, from: ProjectPath, to: ProjectPath)

    suspend fun backup(root: Path, path: ProjectPath): ProjectPath

    suspend fun createDirectory(root: Path, path: ProjectPath)

    /** Copies an external file into the project at [target] (images/audio drop). */
    suspend fun copyFile(source: Path, root: Path, target: ProjectPath)

    suspend fun importRwmod(source: Path, target: Path): ExistingModImportResult

    suspend fun exportRwmod(project: ModProject, root: Path, target: Path)

    suspend fun validate(projectPath: String): ProjectValidation

    fun projectDisplayName(projectPath: String): String
}
