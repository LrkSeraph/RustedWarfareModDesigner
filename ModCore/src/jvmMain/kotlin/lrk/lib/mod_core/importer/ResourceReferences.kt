package lrk.lib.mod_core.importer

import lrk.lib.mod_core.archive.normalizeArchivePath
import lrk.lib.mod_core.model.ResourceKeys
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.util.FileNameRules
import lrk.lib.mod_core.wire.DecodedUnit
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

internal data class ParsedUnit(
    val path: String,
    val sha256: String,
    val unit: DecodedUnit,
    val uuidGenerated: Boolean
)

internal data class AssetPlan(
    val source: String,
    val sourceName: String,
    val kind: ImportedAssetKind,
    val outputName: String,
    val sha256: String,
    val renamed: Boolean
) {
    val outputRelative: String
        get() = when (kind) {
            ImportedAssetKind.IMAGE -> "images/$outputName"
            ImportedAssetKind.AUDIO -> "audio/$outputName"
        }
}

internal data class UnitPlan(
    val source: String,
    val sourceName: String,
    val parsed: ParsedUnit,
    /**
     * Path below the project `units/` root, without extension, using `/`
     * separators. For example `a/b/tank` maps to `units/a/b/tank.json`.
     */
    val unitPath: String,
    val renamed: Boolean
) {
    val outputRelative: String
        get() = "units/$unitPath.json"

    /** Game-facing INI path used by `copyFrom`, mirroring the JSON tree. */
    val iniRelative: String
        get() = "units/$unitPath.ini"
}

internal data class TemplatePlan(
    val source: String,
    val relative: String
)

internal data class IniLineParts(
    val key: String,
    val value: String,
    val delimiterIndex: Int
)

internal fun splitIniLine(line: String): IniLineParts? {
    val colon = line.indexOf(':')
    val equals = line.indexOf('=')
    val delimiter = when {
        colon < 0 -> equals
        equals < 0 -> colon
        else -> minOf(colon, equals)
    }
    if (delimiter < 0) return null
    return IniLineParts(
        key = line.substring(0, delimiter).trim(),
        value = line.substring(delimiter + 1).trim(),
        delimiterIndex = delimiter
    )
}

internal object PathNaming {
    fun sha256(bytes: ByteArray): String {
        return hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    }

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return hex(digest.digest())
    }

    private fun hex(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { index, byte ->
            val value = byte.toInt() and 0xFF
            out[index * 2] = digits[value ushr 4]
            out[index * 2 + 1] = digits[value and 0x0F]
        }
        return String(out)
    }

    fun sanitizeStem(raw: String, fallback: String = "unit"): String {
        return FileNameRules.sanitizeSegment(raw, fallback)
    }

    fun sanitizeFileName(raw: String): String {
        return FileNameRules.sanitizeFileName(raw, "asset")
    }
}

/**
 * Index over normalized archive paths. Tokens may be absolute-from-root
 * (`ROOT:` / `CORE:`), relative to the referencing file, or a unique basename.
 */
internal class FileIndex<T>(
    items: List<T>,
    private val pathOf: (T) -> String,
    private val nameOf: (T) -> String
) {
    private val byPath: MutableMap<String, T> = HashMap()
    private val byLowerPath: MutableMap<String, T> = HashMap()
    private val byName: MutableMap<String, MutableList<T>> = HashMap()

    init {
        items.forEach { item ->
            val path = normalizeArchivePath(pathOf(item)) ?: pathOf(item)
            byPath[path] = item
            byLowerPath[path.lowercase(Locale.ROOT)] = item
            byName.getOrPut(nameOf(item).lowercase(Locale.ROOT)) { mutableListOf() }.add(item)
        }
    }

    fun resolve(
        token: String,
        iniDir: String,
        predicate: (T) -> Boolean = { true }
    ): T? {
        var value = token.trim().replace('\\', '/')
        if (value.isEmpty()) return null
        if (value.startsWith("SHARED:", ignoreCase = true) ||
            value.startsWith("CUSTOM:", ignoreCase = true)
        ) {
            return null
        }

        val rootPrefixed = value.startsWith("ROOT:", ignoreCase = true) ||
            value.startsWith("CORE:", ignoreCase = true)
        if (rootPrefixed) value = value.substring(5).trim()
        if (value.isEmpty() || value.startsWith("/") || DRIVE_LETTER.matches(value)) return null

        val candidates = if (rootPrefixed) {
            listOf(normalizeArchivePath(value))
        } else {
            listOf(
                normalizeArchivePath(if (iniDir.isEmpty()) value else "$iniDir/$value"),
                normalizeArchivePath(value)
            )
        }

        candidates.forEach { candidate ->
            if (candidate == null) return@forEach
            byPath[candidate]?.let { if (predicate(it)) return it }
            byLowerPath[candidate.lowercase(Locale.ROOT)]?.let { if (predicate(it)) return it }
        }

        val basename = value.substringAfterLast('/')
        if (basename.isEmpty()) return null
        val candidatesByName = byName[basename.lowercase(Locale.ROOT)]?.filter(predicate) ?: return null
        return candidatesByName.singleOrNull()
    }

    companion object {
        private val DRIVE_LETTER = Regex("^[A-Za-z]:.*")
    }
}

internal class AssetIndex(plans: List<AssetPlan>) {
    private val index = FileIndex(plans, { it.source }, { it.sourceName })

    fun resolve(token: String, iniDir: String, kind: ImportedAssetKind): AssetPlan? {
        return index.resolve(token, iniDir) { it.kind == kind }
    }
}

internal class ReferenceRewriter(
    private val assets: AssetIndex,
    private val units: FileIndex<UnitPlan>,
    private val templates: FileIndex<TemplatePlan>,
    private val warn: (code: String, message: String, line: Int?, source: String) -> Unit
) {
    fun rewriteUnit(unit: DecodedUnit, iniDir: String, source: String): DecodedUnit {
        return unit.copy(
            document = unit.document.copy(
                sections = unit.document.sections.map { section ->
                    section.copy(
                        properties = section.properties.map { property ->
                            rewriteProperty(property, iniDir, source)
                        }
                    )
                }
            )
        )
    }

    private fun rewriteProperty(
        property: UnitProperty,
        iniDir: String,
        source: String
    ): UnitProperty {
        val replacement = when {
            ResourceKeys.isImageKey(property.key) -> rewriteImageValue(property.value, iniDir, source)
            ResourceKeys.isAudioKey(property.key) -> rewriteAudioValue(property.value, iniDir, source)
            property.key == "copyFrom" -> rewriteCopyFrom(property.value, iniDir, source)
            else -> null
        }
        return if (replacement == null) property else property.copy(value = replacement)
    }

    fun rewriteTemplateText(text: String, iniDir: String, source: String): String {
        val lines = normalizeLines(text)
        return lines.mapIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("[")) {
                return@mapIndexed line
            }
            val parts = splitIniLine(line) ?: return@mapIndexed line
            val replacement = when {
                ResourceKeys.isImageKey(parts.key) -> rewriteImageValue(parts.value, iniDir, source, index + 1)
                ResourceKeys.isAudioKey(parts.key) -> rewriteAudioValue(parts.value, iniDir, source, index + 1)
                parts.key == "copyFrom" -> rewriteCopyFrom(parts.value, iniDir, source, index + 1)
                else -> null
            }
            if (replacement == null) line else line.substring(0, parts.delimiterIndex + 1) + " " + replacement
        }.joinToString("\n")
    }

    fun rewriteModInfoText(text: String, source: String, audioImported: Boolean): String {
        var section = ""
        val lines = normalizeLines(text)
        return lines.mapIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                section = trimmed.substring(1, trimmed.length - 1).trim()
                return@mapIndexed line
            }
            val parts = splitIniLine(line) ?: return@mapIndexed line
            val replacement = when {
                section == "mod" && parts.key == "thumbnail" ->
                    rewriteImageValue(parts.value, "", source, index + 1)

                section == "music" && parts.key == "sourceFolder" && audioImported ->
                    "audio"

                else -> null
            }
            if (replacement == null) line else line.substring(0, parts.delimiterIndex + 1) + " " + replacement
        }.joinToString("\n")
    }

    private fun rewriteImageValue(raw: String, iniDir: String, source: String, line: Int? = null): String? {
        var token = raw.trim()
        if (token.isEmpty()) return null

        var shadow = false
        if (token.startsWith("SHADOW:", ignoreCase = true)) {
            shadow = true
            token = token.substring(7).trim()
        }
        if (token.startsWith("SHARED:", ignoreCase = true) ||
            token.startsWith("CUSTOM:", ignoreCase = true)
        ) {
            return null
        }
        if (token.equals("NONE", ignoreCase = true) ||
            token.startsWith("AUTO", ignoreCase = true)
        ) {
            return null
        }

        val plan = assets.resolve(token, iniDir, ImportedAssetKind.IMAGE)
        if (plan == null) {
            if (looksLikeImagePath(token)) {
                warn("I007", "unresolved image reference: $raw", line, source)
            }
            return null
        }

        val newToken = "ROOT:images/${plan.outputName}"
        return if (shadow) "SHADOW:$newToken" else newToken
    }

    private fun rewriteAudioValue(raw: String, iniDir: String, source: String, line: Int? = null): String? {
        var changed = false
        val parts = raw.split(',').map { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) return@map part

            val volume = VOLUME_SUFFIX.find(trimmed)
            val token = if (volume == null) trimmed else trimmed.substring(0, volume.range.first).trim()
            val suffix = volume?.value ?: ""

            if (token.startsWith("SHARED:", ignoreCase = true) ||
                token.startsWith("CUSTOM:", ignoreCase = true)
            ) {
                return@map trimmed
            }

            val plan = assets.resolve(token, iniDir, ImportedAssetKind.AUDIO)
            if (plan == null) {
                if (looksLikeAudioPath(token)) {
                    warn("I007", "unresolved audio reference: $raw", line, source)
                }
                return@map trimmed
            }

            changed = true
            "ROOT:audio/${plan.outputName}$suffix"
        }
        return if (changed) parts.joinToString(", ") else null
    }

    private fun rewriteCopyFrom(raw: String, iniDir: String, source: String, line: Int? = null): String? {
        var changed = false
        val parts = raw.split(',').map { part ->
            val token = part.trim()
            when {
                token.isEmpty() -> part
                token.endsWith(".ini", ignoreCase = true) -> {
                    val plan = units.resolve(token, iniDir)
                    if (plan == null) {
                        warn("I009", "unresolved copyFrom .ini reference: $raw", line, source)
                        token
                    } else {
                        changed = true
                        "ROOT:${plan.iniRelative}"
                    }
                }

                token.endsWith(".template", ignoreCase = true) -> {
                    val plan = templates.resolve(token, iniDir)
                    if (plan == null) {
                        warn("I009", "unresolved copyFrom .template reference: $raw", line, source)
                        token
                    } else {
                        changed = true
                        "ROOT:${plan.relative}"
                    }
                }

                else -> token
            }
        }
        return if (changed) parts.joinToString(", ") else null
    }

    private fun normalizeLines(text: String): List<String> {
        return text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    }

    private fun looksLikeImagePath(token: String): Boolean {
        val lower = token.lowercase(Locale.ROOT)
        return IMAGE_EXTENSIONS.any { lower.endsWith(".$it") } || token.contains('/') || token.contains('\\')
    }

    private fun looksLikeAudioPath(token: String): Boolean {
        val lower = token.lowercase(Locale.ROOT)
        return AUDIO_EXTENSIONS.any { lower.endsWith(".$it") } || token.contains('/') || token.contains('\\')
    }

    companion object {
        private val VOLUME_SUFFIX = Regex("""(?:\s*:\s*[+-]?(?:\d+(?:\.\d*)?|\.\d+))$""")
        private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "bmp")
        private val AUDIO_EXTENSIONS = setOf("ogg", "wav", "mp3")
    }
}
