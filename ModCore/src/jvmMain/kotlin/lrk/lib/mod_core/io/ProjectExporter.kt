package lrk.lib.mod_core.io

import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.JsonToUnitsIniConverter
import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectIssueCodes
import lrk.lib.mod_core.model.ProjectIssueSeverity
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.wire.DecodedUnit
import lrk.lib.mod_core.wire.ModInfoCodec
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exports the immutable project snapshot as a `.rwmod`.
 *
 * Unit documents are converted to INI before any zip entry is written, so a
 * conversion failure cannot leave a partially written archive. Files come from
 * the project index instead of a second ad-hoc disk scan.
 */
class ProjectExporter(private val root: Path) {
    fun export(project: ModProject, target: Path) {
        val absoluteTarget = target.toAbsolutePath().normalize()
        val parent = absoluteTarget.parent
            ?: throw ProjectPersistenceException("export target has no parent: $target")
        if (!Files.isDirectory(parent)) {
            throw ProjectPersistenceException("export directory does not exist: $parent")
        }

        val unloaded = project.unloadedUnits
        if (unloaded.isNotEmpty()) {
            throw ProjectPersistenceException(
                "cannot export: ${unloaded.size} unit file(s) are not loaded",
                unloaded.map { (path, entry) ->
                    ProjectIssue(
                        ProjectIssueCodes.UNIT_PARSE,
                        ProjectIssueSeverity.ERROR,
                        path.value,
                        "unit is not loaded: ${entry.issue.message}",
                    )
                },
            )
        }

        val unitEntries = project.units.map { unit ->
            when (val converted = JsonToUnitsIniConverter.convert(
                DecodedUnit(unit.id, unit.document),
            )) {
                is ConversionResult.Success -> {
                    val iniPath = unit.path.value.dropLast(".json".length) + ".ini"
                    iniPath to converted.value.toByteArray(StandardCharsets.UTF_8)
                }

                is ConversionResult.Failure -> {
                    val message = converted.issues.joinToString("; ") { "${it.code}: ${it.message}" }
                    throw ProjectPersistenceException(
                        "cannot export unit ${unit.id.value} (${unit.path.value}): $message",
                        converted.issues.map { issue ->
                            ProjectIssue(
                                issue.code,
                                ProjectIssueSeverity.ERROR,
                                unit.path.value,
                                issue.message,
                            )
                        },
                    )
                }
            }
        }

        val temp = parent.resolve(".${absoluteTarget.fileName}.tmp")
        try {
            FileOutputStream(temp.toFile()).use { output ->
                ZipOutputStream(output).use { zip ->
                    zip.setMethod(ZipOutputStream.DEFLATED)
                    zip.setComment(
                        "Build Date: ${Date()}, Project Name: ${project.info.title}, " +
                            "Units Count: ${project.units.size}",
                    )

                    val written = mutableSetOf<String>()
                    fun putEntry(path: String, bytes: ByteArray) {
                        val normalized = ProjectPath.parse(path)
                            ?: throw ProjectPersistenceException("unsafe archive path: $path")
                        val key = normalized.value.lowercase(Locale.ROOT)
                        if (!written.add(key)) {
                            throw ProjectPersistenceException("duplicate archive entry: ${normalized.value}")
                        }
                        zip.putNextEntry(ZipEntry(normalized.value))
                        zip.write(bytes)
                        zip.closeEntry()
                    }

                    putEntry(
                        "mod-info.txt",
                        ModInfoCodec.encode(project.info).toByteArray(StandardCharsets.UTF_8),
                    )

                    val readme = project.entries.entries.firstOrNull { (path, _) ->
                        ProjectFileClassifier.isRootReadme(path)
                    }
                    if (readme != null) {
                        putEntry("README.md", ProjectStorage.readBytes(root, readme.key))
                    }

                    unitEntries.forEach { (path, bytes) -> putEntry(path, bytes) }

                    project.entries.forEach { (path, entry) ->
                        if (entry !is ProjectEntry.File) return@forEach
                        if (ProjectFileClassifier.isModInfo(path)) return@forEach
                        if (ProjectFileClassifier.isRootReadme(path)) return@forEach
                        if (!ProjectFileClassifier.shouldPackage(path)) return@forEach

                        val source = ProjectStorage.resolve(root, path)
                        if (source == absoluteTarget) return@forEach
                        putEntry(path.value, Files.readAllBytes(source))
                    }

                    project.emptyDirectories
                        .sortedBy { it.value }
                        .forEach { directory ->
                            val entryName = "${directory.value}/"
                            if (written.add(entryName.lowercase(Locale.ROOT))) {
                                zip.putNextEntry(ZipEntry(entryName))
                                zip.closeEntry()
                            }
                        }
                }
            }
            try {
                Files.move(
                    temp,
                    absoluteTarget,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, absoluteTarget, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
