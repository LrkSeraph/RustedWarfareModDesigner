package lrk.lib.mod_core.importer

import lrk.lib.mod_core.archive.ArchiveException
import lrk.lib.mod_core.archive.ModArchiveReader
import lrk.lib.mod_core.archive.ModArchives
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.wire.DecodedUnit
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Comparator
import java.util.Locale
import java.util.UUID

/**
 * Imports an existing Rusted Warfare mod into the designer's normalized layout.
 *
 * The source may be either a directory tree or a standard `.rwmod` zip archive.
 * Detection is transparent: directories are read directly, `.rwmod` files are
 * read through [ModArchives] without extracting them to disk.
 *
 * The target may also be a directory or a `.rwmod` archive. A `.rwmod` target is
 * written as a zip containing the normalized layout (`units/<tree>/<name>.json`,
 * `images/`, `audio/`, `mod-info.txt`, templates and other files).
 *
 * Output layout:
 * ```
 * target/
 *   units/<tree>/<name>.json
 *   images/<name>.<ext>
 *   audio/<name>.<ext>
 *   mod-info.txt
 *   README.md                  # optional, copied verbatim when present
 *   ... templates and other files ...
 * ```
 *
 * Unit JSON files preserve the source directory tree below `units/`. A leading
 * source `units/` segment is stripped once, so `units/a/tank.ini` becomes
 * `units/a/tank.json`, while `common/base.ini` becomes `units/common/base.json`.
 * Images and audio stay flat. Path collisions (including case-only differences)
 * append `-<sha256>` to every member of the collision group.
 */
object ExistingModImporter {
    fun importMod(
        source: Path,
        target: Path,
        options: ImportOptions = ImportOptions()
    ): ExistingModImportResult {
        val sourceAbs = source.toAbsolutePath().normalize()
        val targetAbs = target.toAbsolutePath().normalize()
        val issues = mutableListOf<ImportIssue>()

        fun error(code: String, message: String, path: String? = null, line: Int? = null) {
            issues += ImportIssue(code, ImportIssueSeverity.ERROR, message, path, line)
        }

        fun warning(code: String, message: String, path: String? = null, line: Int? = null) {
            issues += ImportIssue(code, ImportIssueSeverity.WARNING, message, path, line)
        }

        fun failure(): ExistingModImportResult {
            return ExistingModImportResult(
                success = false,
                target = targetAbs,
                units = emptyList(),
                assets = emptyList(),
                copiedFiles = emptyList(),
                issues = issues.toList()
            )
        }

        try {
            if (!Files.exists(sourceAbs)) {
                error("I001", "source does not exist: $sourceAbs", sourceAbs.toString())
                return failure()
            }
            if (!Files.isDirectory(sourceAbs) && !ModArchives.isRwmod(sourceAbs)) {
                error("I001", "source must be a directory or a .rwmod archive: $sourceAbs", sourceAbs.toString())
                return failure()
            }

            if (targetAbs == sourceAbs ||
                targetAbs.startsWith(sourceAbs) ||
                sourceAbs.startsWith(targetAbs)
            ) {
                error("I002", "target must not be the source or inside/above it: $targetAbs", targetAbs.toString())
                return failure()
            }
            if (Files.isSymbolicLink(targetAbs)) {
                error("I002", "target must not be a symbolic link: $targetAbs", targetAbs.toString())
                return failure()
            }
            val parent = targetAbs.parent
            if (parent == null || !Files.isDirectory(parent)) {
                error("I002", "target parent directory does not exist: $parent", targetAbs.toString())
                return failure()
            }

            val targetIsArchive = ModArchives.isRwmod(targetAbs)
            if (targetIsArchive) {
                if (Files.exists(targetAbs)) {
                    error("I002", "target archive already exists: $targetAbs", targetAbs.toString())
                    return failure()
                }
            } else if (Files.exists(targetAbs)) {
                if (!Files.isDirectory(targetAbs)) {
                    error("I002", "target exists and is not a directory: $targetAbs", targetAbs.toString())
                    return failure()
                }
                if (!isEmptyDirectory(targetAbs)) {
                    error("I002", "target directory is not empty: $targetAbs", targetAbs.toString())
                    return failure()
                }
            }

            val reader = try {
                ModArchives.openReader(sourceAbs)
            } catch (e: ArchiveException) {
                error("I001", "cannot open source: ${e.message}", sourceAbs.toString())
                return failure()
            }

            return reader.use {
                importFromReader(reader, targetAbs, targetIsArchive, options, issues)
            }
        } catch (e: IOException) {
            error("I003", "I/O error during import: ${e.message}", sourceAbs.toString())
            return failure()
        } catch (e: UncheckedIOException) {
            error("I003", "I/O error while scanning source: ${e.message}", sourceAbs.toString())
            return failure()
        } catch (e: SecurityException) {
            error("I003", "access denied during import: ${e.message}", sourceAbs.toString())
            return failure()
        }
    }

    private fun importFromReader(
        reader: ModArchiveReader,
        target: Path,
        targetIsArchive: Boolean,
        options: ImportOptions,
        issues: MutableList<ImportIssue>
    ): ExistingModImportResult {
        fun error(code: String, message: String, path: String? = null, line: Int? = null) {
            issues += ImportIssue(code, ImportIssueSeverity.ERROR, message, path, line)
        }

        fun warning(code: String, message: String, path: String? = null, line: Int? = null) {
            issues += ImportIssue(code, ImportIssueSeverity.WARNING, message, path, line)
        }

        fun failure(): ExistingModImportResult {
            return ExistingModImportResult(
                success = false,
                target = target,
                units = emptyList(),
                assets = emptyList(),
                copiedFiles = emptyList(),
                issues = issues.toList()
            )
        }

        reader.warnings.forEach { skipped ->
            warning("I011", "skipped symbolic link: $skipped", skipped)
        }
        val entries = scan(reader, options)
        val parsedUnits = mutableListOf<ParsedUnit>()

        entries.filter { it.kind == SourceKind.INI }.forEach { entry ->
            val bytes = try {
                reader.readBytes(entry.path)
            } catch (e: IOException) {
                error("I003", "cannot read ${entry.path}: ${e.message}", entry.path)
                return@forEach
            }
            val text = decodeUtf8(bytes)
            if (text == null) {
                error("I004", "INI file is not valid UTF-8: ${entry.path}", entry.path)
                return@forEach
            }
            when (val result = UnitsIniToJsonConverter.convert(text, options.uuidProvider)) {
                is ConversionResult.Success -> {
                    result.report.warnings.forEach { conversionWarning ->
                        warning(
                            conversionWarning.code,
                            conversionWarning.message,
                            entry.path,
                            conversionWarning.line
                        )
                    }
                    parsedUnits += ParsedUnit(
                        path = entry.path,
                        sha256 = PathNaming.sha256(bytes),
                        unit = result.value,
                        uuidGenerated = result.report.uuidGenerated
                    )
                }

                is ConversionResult.Failure -> {
                    result.issues.forEach { issue ->
                        error(issue.code, issue.message, entry.path, issue.line)
                    }
                }
            }
        }

        if (issues.any { it.severity == ImportIssueSeverity.ERROR }) {
            return failure()
        }

        val unitPlans = planUnits(parsedUnits, issues)
        val assetPlans = planAssets(entries, reader, issues)
        val templatePlans = entries
            .filter { it.kind == SourceKind.TEMPLATE }
            .map { TemplatePlan(it.path, it.path) }

        val unitIndex = FileIndex<UnitPlan>(unitPlans, { it.source }, { it.sourceName })
        val templateIndex = FileIndex<TemplatePlan>(templatePlans, { it.source }, { it.source.substringAfterLast('/') })
        val assetIndex = AssetIndex(assetPlans)
        val rewriter = ReferenceRewriter(
            assets = assetIndex,
            units = unitIndex,
            templates = templateIndex
        ) { code, message, line, path ->
            warning(code, message, path, line)
        }

        val rewrittenByOutput = LinkedHashMap<String, DecodedUnit>()
        unitPlans.distinctBy { it.outputRelative }.forEach { plan ->
            rewrittenByOutput[plan.outputRelative] = if (options.rewriteResourceReferences) {
                rewriter.rewriteUnit(
                    plan.parsed.unit,
                    plan.source.substringBeforeLast('/', ""),
                    plan.source
                )
            } else {
                plan.parsed.unit
            }
        }

        val audioImported = assetPlans.any { it.kind == ImportedAssetKind.AUDIO }
        val importedUnits = unitPlans.map { plan ->
            ImportedUnit(
                source = plan.source,
                output = plan.outputRelative,
                sha256 = plan.parsed.sha256,
                renamed = plan.renamed,
                uuidGenerated = plan.parsed.uuidGenerated,
                unit = rewrittenByOutput.getValue(plan.outputRelative)
            )
        }
        val importedAssets = assetPlans.map { plan ->
            ImportedAsset(
                source = plan.source,
                output = plan.outputRelative,
                kind = plan.kind,
                sha256 = plan.sha256,
                renamed = plan.renamed
            )
        }

        val staging = stagingPath(target, targetIsArchive)
        val writtenTargets = mutableSetOf<String>()
        val copiedFiles = mutableListOf<String>()
        val writer = try {
            ModArchives.openWriter(staging)
        } catch (e: Exception) {
            deleteRecursively(staging)
            throw e
        }
        try {
            writer.ensureDirectory("units")
            writer.ensureDirectory("images")
            writer.ensureDirectory("audio")

            rewrittenByOutput.forEach { (output, unit) ->
                writer.ensureDirectory(output.substringBeforeLast('/'))
                writer.write(output, UnitJsonCodec.encode(unit.id, unit.document).toByteArray(StandardCharsets.UTF_8))
                writtenTargets += output.lowercase(Locale.ROOT)
            }

            val writtenAssets = mutableSetOf<String>()
            assetPlans.forEach { plan ->
                val key = plan.outputRelative.lowercase(Locale.ROOT)
                if (writtenAssets.add(key)) {
                    reader.openStream(plan.source).use { input ->
                        writer.write(plan.outputRelative, input)
                    }
                    writtenTargets += key
                }
            }

            val writtenTemplates = mutableSetOf<String>()
            templatePlans.forEach { plan ->
                if (!writtenTemplates.add(plan.relative)) return@forEach
                val bytes = reader.readBytes(plan.source)
                val text = decodeUtf8(bytes)
                if (text == null) {
                    warning("I013", "template is not valid UTF-8; copied byte-for-byte: ${plan.relative}", plan.source)
                    writer.write(plan.relative, bytes)
                } else {
                    val rewritten = if (options.rewriteResourceReferences) {
                        rewriter.rewriteTemplateText(text, plan.source.substringBeforeLast('/', ""), plan.source)
                    } else {
                        text
                    }
                    writer.write(plan.relative, ensureTrailingNewline(rewritten).toByteArray(StandardCharsets.UTF_8))
                }
                writtenTargets += plan.relative.lowercase(Locale.ROOT)
                copiedFiles += plan.relative
            }

            val modInfoEntry = entries.firstOrNull { it.kind == SourceKind.MOD_INFO }
            if (modInfoEntry == null) {
                warning("I010", "mod-info.txt is missing; generated a minimal one", "mod-info.txt")
                val title = importTitle(reader.displayName)
                val generated = "[mod]\ntitle: $title\ndescription: Imported from an existing mod.\n"
                writer.write("mod-info.txt", generated.toByteArray(StandardCharsets.UTF_8))
            } else {
                val bytes = reader.readBytes(modInfoEntry.path)
                val text = decodeUtf8(bytes)
                if (text == null) {
                    warning("I013", "mod-info.txt is not valid UTF-8; copied byte-for-byte", modInfoEntry.path)
                    writer.write("mod-info.txt", bytes)
                } else {
                    val rewritten = if (options.rewriteResourceReferences) {
                        rewriter.rewriteModInfoText(text, modInfoEntry.path, audioImported)
                    } else {
                        text
                    }
                    writer.write(
                        "mod-info.txt",
                        ensureTrailingNewline(rewritten).toByteArray(StandardCharsets.UTF_8)
                    )
                }
                copiedFiles += "mod-info.txt"
            }
            writtenTargets += "mod-info.txt"

            val readmeEntries = entries.filter { it.kind == SourceKind.README }
            if (readmeEntries.size > 1) {
                warning(
                    "I014",
                    "multiple root README.md variants found; only the first is copied",
                    readmeEntries.first().path
                )
            }
            readmeEntries.firstOrNull()?.let { entry ->
                // README.md is an attached project document, so it is copied even
                // when copyOtherFiles is disabled. Its bytes are never rewritten.
                writer.write("README.md", reader.readBytes(entry.path))
                writtenTargets += "readme.md"
                copiedFiles += "README.md"
            }

            if (options.copyOtherFiles) {
                entries.filter { it.kind == SourceKind.OTHER }.forEach { entry ->
                    if (writtenTargets.contains(entry.path.lowercase(Locale.ROOT)) ||
                        isReservedPath(entry.path)
                    ) {
                        warning("I012", "skipped other file because its target path is already used: ${entry.path}", entry.path)
                        return@forEach
                    }
                    reader.openStream(entry.path).use { input ->
                        writer.write(entry.path, input)
                    }
                    writtenTargets += entry.path.lowercase(Locale.ROOT)
                    copiedFiles += entry.path
                }
            }

            writer.close()
            commit(staging, target)
        } catch (e: Exception) {
            try {
                writer.close()
            } catch (_: IOException) {
                // Best-effort close; the original failure is more useful.
            }
            deleteRecursively(staging)
            throw e
        }

        return ExistingModImportResult(
            success = true,
            target = target,
            units = importedUnits,
            assets = importedAssets,
            copiedFiles = copiedFiles.sorted(),
            issues = issues.toList()
        )
    }

    private fun importTitle(displayName: String): String {
        val fileName = runCatching { Path.of(displayName).fileName?.toString() }.getOrNull()
        return fileName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "Imported Mod"
    }

    private fun stagingPath(target: Path, targetIsArchive: Boolean): Path {
        val parent = requireNotNull(target.parent)
        val name = target.fileName.toString()
        val suffix = if (targetIsArchive) ".rwmod" else ""
        return parent.resolve(".$name.import-${UUID.randomUUID()}$suffix")
    }

    private fun commit(staging: Path, target: Path) {
        if (Files.exists(target)) {
            Files.delete(target)
        }
        try {
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(staging, target)
        }
    }

    private fun scan(
        reader: ModArchiveReader,
        options: ImportOptions
    ): List<SourceEntry> {
        val imageExtensions = options.imageExtensions.map { it.lowercase(Locale.ROOT) }.toSet()
        val audioExtensions = options.audioExtensions.map { it.lowercase(Locale.ROOT) }.toSet()
        return reader.entries.mapNotNull { entry ->
            val fileName = entry.path.substringAfterLast('/')
            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val kind = when {
                !entry.path.contains('/') && fileName.equals("mod-info.txt", ignoreCase = true) -> SourceKind.MOD_INFO
                !entry.path.contains('/') && fileName.equals("README.md", ignoreCase = true) -> SourceKind.README
                extension == "ini" -> SourceKind.INI
                extension in imageExtensions -> SourceKind.IMAGE
                extension in audioExtensions -> SourceKind.AUDIO
                extension == "template" -> SourceKind.TEMPLATE
                else -> SourceKind.OTHER
            }
            SourceEntry(entry.path, fileName, kind)
        }.sortedBy { it.path }
    }

    private fun planUnits(
        parsedUnits: List<ParsedUnit>,
        issues: MutableList<ImportIssue>
    ): List<UnitPlan> {
        val groups = parsedUnits.groupBy { unitOutputPath(it.path).lowercase(Locale.ROOT) }
        val plans = groups.values.flatMap { group ->
            val basePath = unitOutputPath(group.first().path)
            group.map { parsed ->
                val unitPath = if (group.size > 1) appendHash(basePath, parsed.sha256) else basePath
                UnitPlan(
                    source = parsed.path,
                    sourceName = parsed.path.substringAfterLast('/'),
                    parsed = parsed,
                    unitPath = unitPath,
                    renamed = group.size > 1
                )
            }
        }

        plans.groupBy { it.outputRelative.lowercase(Locale.ROOT) }.forEach { (_, duplicates) ->
            if (duplicates.size > 1) {
                issues += ImportIssue(
                    code = "I005",
                    severity = ImportIssueSeverity.WARNING,
                    message = "multiple INI files map to ${duplicates.first().outputRelative}; identical content is written once",
                    source = duplicates.first().source
                )
            }
        }

        return plans.sortedBy { it.source }
    }

    private fun planAssets(
        entries: List<SourceEntry>,
        reader: ModArchiveReader,
        issues: MutableList<ImportIssue>
    ): List<AssetPlan> {
        val assetEntries = entries.filter { it.kind == SourceKind.IMAGE || it.kind == SourceKind.AUDIO }
        val groups = assetEntries.groupBy { it.path.substringAfterLast('/').lowercase(Locale.ROOT) }
        val plans = groups.values.flatMap { group ->
            val groupSafeName = PathNaming.sanitizeFileName(group.first().path.substringAfterLast('/'))
            val groupDot = groupSafeName.lastIndexOf('.')
            val groupStem = if (groupDot > 0) groupSafeName.substring(0, groupDot) else groupSafeName
            val groupExtension = if (groupDot > 0) groupSafeName.substring(groupDot + 1).lowercase(Locale.ROOT) else ""
            group.map { entry ->
                val hash = reader.openStream(entry.path).use { PathNaming.sha256(it) }
                val safeName = PathNaming.sanitizeFileName(entry.path.substringAfterLast('/'))
                val dot = safeName.lastIndexOf('.')
                val stem = if (dot > 0) safeName.substring(0, dot) else safeName
                val extension = if (dot > 0) safeName.substring(dot + 1).lowercase(Locale.ROOT) else ""
                val normalizedName = if (extension.isEmpty()) stem else "$stem.$extension"
                val outputName = if (group.size > 1) {
                    if (groupExtension.isEmpty()) "$groupStem-$hash" else "$groupStem-$hash.$groupExtension"
                } else {
                    normalizedName
                }
                AssetPlan(
                    source = entry.path,
                    sourceName = entry.fileName,
                    kind = if (entry.kind == SourceKind.IMAGE) ImportedAssetKind.IMAGE else ImportedAssetKind.AUDIO,
                    outputName = outputName,
                    sha256 = hash,
                    renamed = group.size > 1
                )
            }
        }

        plans.groupBy { it.outputRelative.lowercase(Locale.ROOT) }.forEach { (_, duplicates) ->
            if (duplicates.size > 1) {
                issues += ImportIssue(
                    code = "I006",
                    severity = ImportIssueSeverity.WARNING,
                    message = "multiple assets map to ${duplicates.first().outputRelative}; identical content is written once",
                    source = duplicates.first().source
                )
            }
        }

        val used = mutableMapOf<String, AssetPlan>()
        return plans.map { plan ->
            val key = plan.outputRelative.lowercase(Locale.ROOT)
            val existing = used[key]
            when {
                existing == null -> {
                    used[key] = plan
                    plan
                }

                existing.sha256 == plan.sha256 -> {
                    // Identical content intentionally shares one target; the writer deduplicates it.
                    plan
                }

                else -> {
                    val dot = plan.outputName.lastIndexOf('.')
                    val stem = if (dot > 0) plan.outputName.substring(0, dot) else plan.outputName
                    val extension = if (dot > 0) plan.outputName.substring(dot + 1).lowercase(Locale.ROOT) else ""
                    val renamed = if (extension.isEmpty()) "$stem-${plan.sha256}" else "$stem-${plan.sha256}.$extension"
                    val fixed = plan.copy(outputName = renamed, renamed = true)
                    if (used.put(fixed.outputRelative.lowercase(Locale.ROOT), fixed) != null) {
                        issues += ImportIssue(
                            code = "I006",
                            severity = ImportIssueSeverity.WARNING,
                            message = "duplicate asset target: ${fixed.outputRelative}",
                            source = plan.source
                        )
                    }
                    fixed
                }
            }
        }.sortedBy { it.source }
    }

    /**
     * Maps a source INI path to its extension-less path below `units/`.
     *
     * A leading `units/` directory is stripped once so that a normal mod
     * (`units/a/tank.ini`) does not become `units/units/a/tank.json`.
     * Each path segment is sanitized independently; the tree shape is kept.
     */
    private fun unitOutputPath(path: String): String {
        val rawParent = path.substringBeforeLast('/', "")
        val rawTree = rawParent.split('/').filter { it.isNotEmpty() }
        val tree = if (rawTree.firstOrNull()?.equals("units", ignoreCase = true) == true) {
            rawTree.drop(1)
        } else {
            rawTree
        }
        val safeTree = tree.map { PathNaming.sanitizeStem(it, fallback = "dir") }
        val fileName = path.substringAfterLast('/')
        val rawStem = fileName.substringBeforeLast('.', fileName)
        val safeStem = PathNaming.sanitizeStem(rawStem)
        return (safeTree + safeStem).joinToString("/")
    }

    private fun appendHash(path: String, hash: String): String {
        val parent = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val renamed = "$name-$hash"
        return if (parent.isEmpty()) renamed else "$parent/$renamed"
    }

    private fun decodeUtf8(bytes: ByteArray): String? {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    private fun ensureTrailingNewline(text: String): String {
        return if (text.endsWith("\n")) text else "$text\n"
    }

    private fun isEmptyDirectory(path: Path): Boolean {
        return Files.list(path).use { !it.findAny().isPresent }
    }

    private fun isReservedPath(path: String): Boolean {
        val lower = path.lowercase(Locale.ROOT)
        return lower == "units" || lower == "images" || lower == "audio"
    }

    private fun deleteRecursively(path: Path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        try {
            if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                Files.walk(path).use { stream ->
                    stream.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
                }
            } else {
                Files.deleteIfExists(path)
            }
        } catch (_: IOException) {
            // Best-effort cleanup; the original import error is more useful.
        }
    }

    private enum class SourceKind {
        INI,
        IMAGE,
        AUDIO,
        TEMPLATE,
        MOD_INFO,
        README,
        OTHER
    }

    private data class SourceEntry(
        val path: String,
        val fileName: String,
        val kind: SourceKind
    )
}
