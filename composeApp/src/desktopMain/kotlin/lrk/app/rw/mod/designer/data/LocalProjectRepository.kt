package lrk.app.rw.mod.designer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lrk.app.rw.mod.designer.model.NewProjectRequest
import lrk.lib.mod_core.importer.ExistingModImporter
import lrk.lib.mod_core.importer.ExistingModImportResult
import lrk.lib.mod_core.io.LoadedProject
import lrk.lib.mod_core.io.ProjectExporter
import lrk.lib.mod_core.io.ProjectLoader
import lrk.lib.mod_core.io.ProjectStorage
import lrk.lib.mod_core.io.ProjectWriter
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectLayout
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.wire.ModInfoCodec
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Desktop/JVM implementation backed by ModCore IO. */
class LocalProjectRepository : ProjectRepository {
    private val loader = ProjectLoader()

    override suspend fun load(projectPath: String): LoadedProject = withContext(Dispatchers.IO) {
        loader.load(Path.of(projectPath.normalizePathInput()))
    }

    override suspend fun createProject(request: NewProjectRequest): LoadedProject =
        withContext(Dispatchers.IO) {
            require(request.name.isNotBlank()) { "project name must not be blank" }
            require(request.path.isNotBlank()) { "project path must not be blank" }

            val projectDir = File(request.path.normalizePathInput())
            if (projectDir.exists()) {
                require(projectDir.isDirectory) { "project path exists and is not a directory" }
                require(projectDir.listFiles().isNullOrEmpty()) { "project directory is not empty" }
            }
            require(projectDir.mkdirs() || projectDir.isDirectory) {
                "cannot create project directory: ${projectDir.absolutePath}"
            }

            val root = projectDir.toPath().toAbsolutePath().normalize()
            val writer = ProjectWriter(root)
            writer.writeNewProject(
                ModInfo(
                    title = request.name.trim(),
                    description = request.description.trim(),
                    minVersion = request.minVersion,
                ),
            )
            loader.load(root)
        }

    override suspend fun writeUnit(
        root: Path,
        path: ProjectPath,
        unit: ProjectEntry.Unit,
    ) = withContext(Dispatchers.IO) {
        ProjectWriter(root).writeUnit(path, unit)
    }

    override suspend fun writeModInfo(root: Path, info: ModInfo) = withContext(Dispatchers.IO) {
        ProjectWriter(root).writeModInfo(info)
    }

    override suspend fun writeText(root: Path, path: ProjectPath, content: String) =
        withContext(Dispatchers.IO) {
            ProjectWriter(root).writeText(path, content)
        }

    override suspend fun readText(root: Path, path: ProjectPath): String =
        withContext(Dispatchers.IO) {
            ProjectWriter(root).readText(path)
        }

    override suspend fun move(root: Path, from: ProjectPath, to: ProjectPath) =
        withContext(Dispatchers.IO) {
            ProjectWriter(root).move(from, to)
        }

    override suspend fun backup(root: Path, path: ProjectPath): ProjectPath =
        withContext(Dispatchers.IO) {
            ProjectWriter(root).backup(path)
        }

    override suspend fun createDirectory(root: Path, path: ProjectPath) =
        withContext(Dispatchers.IO) {
            ProjectWriter(root).createDirectory(path)
        }

    override suspend fun copyFile(source: Path, root: Path, target: ProjectPath) =
        withContext(Dispatchers.IO) {
            require(Files.isRegularFile(source)) { "source is not a file: $source" }
            val destination = ProjectStorage.resolve(root, target)
            destination.parent?.let { Files.createDirectories(it) }
            Files.copy(source, destination)
            Unit
        }

    override suspend fun importRwmod(source: Path, target: Path): ExistingModImportResult =
        withContext(Dispatchers.IO) {
            ExistingModImporter.importMod(source, target)
        }

    override suspend fun exportRwmod(project: ModProject, root: Path, target: Path) =
        withContext(Dispatchers.IO) {
            require(project.isNotEmpty()) { "cannot export an empty project" }
            ProjectExporter(root).export(project, target)
        }

    override suspend fun validate(projectPath: String): ProjectValidation =
        withContext(Dispatchers.IO) {
            if (projectPath.isBlank()) {
                return@withContext ProjectValidation(false, "project path is empty")
            }
            val dir = File(projectPath.normalizePathInput())
            when {
                !dir.exists() -> ProjectValidation(false, "project directory does not exist")
                !dir.isDirectory -> ProjectValidation(false, "project path is not a directory")
                !File(dir, ProjectLayout.MOD_INFO_FILE_NAME).isFile &&
                    !File(dir, ProjectLayout.UNITS_DIR).isDirectory ->
                    ProjectValidation(false, "directory does not contain mod-info.txt or units/")

                else -> ProjectValidation(true)
            }
        }

    override fun projectDisplayName(projectPath: String): String {
        val directory = File(projectPath.normalizePathInput())
        val modInfo = runCatching {
            val file = File(directory, ProjectLayout.MOD_INFO_FILE_NAME)
            if (file.isFile) ModInfoCodec.decode(file.readText(StandardCharsets.UTF_8)) else null
        }.getOrNull()
        return modInfo?.title?.takeIf { it.isNotBlank() }
            ?: directory.name.takeIf { it.isNotBlank() }
            ?: projectPath
    }
}
