package lrk.lib.mod_core.io

import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectBuilder
import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectIssueCodes
import lrk.lib.mod_core.model.ProjectIssueSeverity
import lrk.lib.mod_core.model.ProjectLayout
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.isUnitJsonPath
import lrk.lib.mod_core.wire.ModInfoCodec
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

data class LoadedProject(
    val root: Path,
    val project: ModProject,
    val issues: List<ProjectIssue>,
) {
    val success: Boolean
        get() = issues.none { it.severity == ProjectIssueSeverity.ERROR }
}

/**
 * Loads a project directory into the immutable [ModProject] snapshot.
 *
 * Unit-level failures never abort the whole load: the path becomes an
 * `UnloadedUnit` entry and the same problem is reported in [issues]. The file tree
 * is built from the same entries, so a broken unit remains visible.
 */
class ProjectLoader {
    fun load(projectRoot: Path): LoadedProject {
        val root = projectRoot.toAbsolutePath().normalize()
        if (!Files.isDirectory(root)) {
            return LoadedProject(
                root = root,
                project = ModProject.EMPTY,
                issues = listOf(
                    ProjectIssue(
                        ProjectIssueCodes.ROOT_MISSING,
                        ProjectIssueSeverity.ERROR,
                        root.toString(),
                        "project directory does not exist or is not a directory",
                    ),
                ),
            )
        }

        val issues = mutableListOf<ProjectIssue>()
        val builder = ProjectBuilder()
        val canonicalModInfo = ProjectPath.require(ProjectLayout.MOD_INFO_FILE_NAME)
        val modInfoPath = findModInfoPath(root) ?: canonicalModInfo
        var info = ModInfo()

        val modInfoFile = root.resolve(modInfoPath.value)
        if (!Files.isRegularFile(modInfoFile, LinkOption.NOFOLLOW_LINKS)) {
            issues += ProjectIssue(
                ProjectIssueCodes.MOD_INFO_MISSING,
                ProjectIssueSeverity.WARNING,
                modInfoPath.value,
                "mod-info.txt is missing",
            )
        } else {
            // Always index the canonical path, even when the file is named
            // MOD-INFO.TXT; the writer writes the canonical name.
            builder.addFile(canonicalModInfo)
            info = try {
                ModInfoCodec.decode(Files.readString(modInfoFile, StandardCharsets.UTF_8))
            } catch (e: Exception) {
                issues += ProjectIssue(
                    ProjectIssueCodes.MOD_INFO_PARSE,
                    ProjectIssueSeverity.ERROR,
                    modInfoPath.value,
                    "cannot parse mod-info.txt: ${e.message}",
                )
                ModInfo()
            }
        }
        builder.setInfo(info)

        val scanned = mutableListOf<ProjectPath>()
        var sawJsonUnit = false
        var sawLegacyIni = false
        try {
            Files.walk(root).use { stream ->
                stream.forEach { file ->
                    if (file == root) return@forEach
                    if (Files.isSymbolicLink(file)) return@forEach
                    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return@forEach

                    val rawRelative = root.relativize(file).toString().replace('\\', '/')
                    val path = ProjectPath.parse(rawRelative)
                    if (path == null) {
                        issues += ProjectIssue(
                            ProjectIssueCodes.UNSAFE_UNIT_PATH,
                            ProjectIssueSeverity.ERROR,
                            rawRelative,
                            "unsafe project path",
                        )
                        return@forEach
                    }
                    if (!ProjectFileClassifier.shouldIndex(path)) return@forEach
                    scanned += path
                    if (path == modInfoPath || ProjectFileClassifier.isModInfo(path)) return@forEach

                    if (path.isUnitJsonPath()) {
                        sawJsonUnit = true
                        loadUnit(path, file, builder, issues)
                    } else {
                        if (path.value.startsWith("units/") && path.extension == "ini") {
                            sawLegacyIni = true
                        }
                        builder.addFile(path)
                    }
                }
            }
        } catch (e: IOException) {
            issues += ProjectIssue(
                ProjectIssueCodes.ROOT_MISSING,
                ProjectIssueSeverity.ERROR,
                root.toString(),
                "cannot scan project directory: ${e.message}",
            )
        } catch (e: UncheckedIOException) {
            issues += ProjectIssue(
                ProjectIssueCodes.ROOT_MISSING,
                ProjectIssueSeverity.ERROR,
                root.toString(),
                "cannot scan project directory: ${e.message}",
            )
        }

        if (sawLegacyIni && !sawJsonUnit) {
            issues += ProjectIssue(
                ProjectIssueCodes.LEGACY_INI,
                ProjectIssueSeverity.WARNING,
                ProjectLayout.UNITS_DIR,
                "project contains legacy .ini units; only .json units are loaded",
            )
        }

        // Directories with no indexed file are represented explicitly so empty
        // folders created in the GUI survive a reload.
        try {
            Files.walk(root).use { stream ->
                stream.forEach { directory ->
                    if (directory == root) return@forEach
                    if (Files.isSymbolicLink(directory)) return@forEach
                    if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return@forEach
                    val rawRelative = root.relativize(directory).toString().replace('\\', '/')
                    val path = ProjectPath.parse(rawRelative) ?: return@forEach
                    if (!ProjectFileClassifier.shouldIndex(path)) return@forEach
                    if (scanned.none { it.startsWith(path) }) {
                        builder.addEmptyDirectory(path)
                    }
                }
            }
        } catch (e: IOException) {
            // Empty directories are a convenience; a scan failure must not hide files.
        } catch (e: UncheckedIOException) {
            // Same as above.
        }

        val built = builder.build()
        return LoadedProject(
            root = root,
            project = built.project,
            issues = issues + built.issues,
        )
    }

    private fun findModInfoPath(root: Path): ProjectPath? {
        val files = root.toFile().listFiles() ?: return null
        val match = files.firstOrNull {
            it.isFile && it.name.equals(ProjectLayout.MOD_INFO_FILE_NAME, ignoreCase = true)
        } ?: return null
        return ProjectPath.parse(match.name)
    }

    private fun loadUnit(
        path: ProjectPath,
        file: Path,
        builder: ProjectBuilder,
        issues: MutableList<ProjectIssue>,
    ) {
        val text = try {
            Files.readString(file, StandardCharsets.UTF_8)
        } catch (e: IOException) {
            val issue = ProjectIssue(
                ProjectIssueCodes.UNIT_READ,
                ProjectIssueSeverity.ERROR,
                path.value,
                "cannot read unit file: ${e.message}",
            )
            issues += issue
            builder.addUnloadedUnit(path, issue)
            return
        }

        when (val decoded = UnitJsonCodec.decode(text)) {
            is UnitDecodeResult.Failure -> {
                val message = decoded.issues.joinToString("; ") { "${it.path}: ${it.message}" }
                val issue = ProjectIssue(
                    ProjectIssueCodes.UNIT_PARSE,
                    ProjectIssueSeverity.ERROR,
                    path.value,
                    message,
                )
                issues += issue
                builder.addUnloadedUnit(path, issue)
            }

            is UnitDecodeResult.Success -> {
                decoded.issues.forEach { diagnostic ->
                    issues += ProjectIssue(
                        diagnostic.code,
                        ProjectIssueSeverity.WARNING,
                        path.value,
                        "${diagnostic.path}: ${diagnostic.message}",
                    )
                }
                val duplicatePath = builder.unitPathFor(decoded.unit.id)
                if (duplicatePath != null) {
                    val issue = ProjectIssue(
                        ProjectIssueCodes.DUPLICATE_UUID,
                        ProjectIssueSeverity.ERROR,
                        path.value,
                        "duplicate unit uuid: ${decoded.unit.id.value} (already at ${duplicatePath.value})",
                    )
                    issues += issue
                    builder.addUnloadedUnit(path, issue)
                    return
                }
                if (!builder.addUnit(path, decoded.unit.id, decoded.unit.document)) {
                    // The builder already recorded a duplicate path or unsafe path.
                    return
                }
            }
        }
    }
}
