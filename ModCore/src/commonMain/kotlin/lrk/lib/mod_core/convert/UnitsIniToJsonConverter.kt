package lrk.lib.mod_core.convert

import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection
import lrk.lib.mod_core.util.Uuids
import lrk.lib.mod_core.wire.DecodedUnit

/**
 * Converts one unit `.ini` file into the JSON IR document.
 *
 * The converter is syntax-only: it does not lint, and it does not expand
 * templates, `copyFrom`, `@define`, `${...}` or `%{...}`. Comments and
 * `[comment_*]` sections are the only intentionally dropped content.
 */
object UnitsIniToJsonConverter {
    fun convert(
        ini: String,
        uuidProvider: () -> String = { Uuids.random() },
    ): ConversionResult<DecodedUnit> {
        val issues = mutableListOf<ConversionIssue>()
        val warnings = mutableListOf<ConversionIssue>()

        val sections = mutableListOf<UnitSection>()
        var nextSectionId = 0L
        var nextPropertyId = 0L
        var currentSection: MutableSection? = null
        var mode = Mode.NORMAL

        var commentLinesDropped = 0
        var commentSectionsDropped = 0
        var metadataSectionsSeen = 0

        var uuidOccurrences = 0
        var lastNonEmptyUuid: String? = null
        var emptyUuidSeen = false

        fun flushCurrentSection() {
            currentSection?.let { section ->
                sections += UnitSection(
                    id = SectionId(section.id),
                    name = section.name,
                    properties = section.properties.toList(),
                )
            }
            currentSection = null
        }

        fun error(code: String, line: Int, message: String) {
            issues += ConversionIssue(
                code = code,
                severity = ConversionSeverity.ERROR,
                message = message,
                line = line,
            )
        }

        fun parseSectionHeader(trimmed: String, lineNumber: Int) {
            flushCurrentSection()
            mode = Mode.NORMAL

            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                error("C001", lineNumber, "malformed section header: $trimmed")
                return
            }

            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isEmpty()) {
                error("C005", lineNumber, "empty section name")
                return
            }
            if (inner.contains('[') || inner.contains(']') || inner.contains('\r') || inner.contains('\n')) {
                error("C006", lineNumber, "invalid section name: $inner")
                return
            }

            when {
                inner == "comment_metadata" -> {
                    metadataSectionsSeen++
                    mode = Mode.METADATA
                }

                inner.startsWith("comment_") -> {
                    commentSectionsDropped++
                    mode = Mode.COMMENT
                }

                else -> {
                    nextSectionId++
                    currentSection = MutableSection(nextSectionId, inner)
                }
            }
        }

        val normalized = ini.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val lines = normalized.split('\n')

        lines.forEachIndexed { index, rawLine ->
            val lineNumber = index + 1
            val trimmed = rawLine.trim()

            when (mode) {
                Mode.COMMENT -> {
                    if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                        parseSectionHeader(trimmed, lineNumber)
                    }
                }

                Mode.METADATA -> {
                    if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                        parseSectionHeader(trimmed, lineNumber)
                        return@forEachIndexed
                    }
                    if (trimmed.isEmpty()) return@forEachIndexed

                    val property = splitProperty(trimmed) ?: return@forEachIndexed
                    if (property.first == "uuid") {
                        uuidOccurrences++
                        if (property.second.isEmpty()) {
                            emptyUuidSeen = true
                        } else {
                            lastNonEmptyUuid = property.second
                        }
                    }
                }

                Mode.NORMAL -> {
                    if (trimmed.isEmpty()) return@forEachIndexed
                    if (trimmed.startsWith("#") || trimmed.startsWith(";")) {
                        commentLinesDropped++
                        return@forEachIndexed
                    }
                    if (trimmed.startsWith("[")) {
                        parseSectionHeader(trimmed, lineNumber)
                        return@forEachIndexed
                    }

                    val section = currentSection
                    if (section == null) {
                        error("C002", lineNumber, "property outside any section: $trimmed")
                        return@forEachIndexed
                    }

                    val property = splitProperty(trimmed)
                    if (property == null) {
                        error("C003", lineNumber, "property line has neither ':' nor '=': $trimmed")
                        return@forEachIndexed
                    }
                    if (property.first.isEmpty()) {
                        error("C004", lineNumber, "empty property key: $trimmed")
                        return@forEachIndexed
                    }

                    nextPropertyId++
                    section.properties += UnitProperty(
                        id = PropertyId(nextPropertyId),
                        key = property.first,
                        value = property.second,
                    )
                }
            }
        }

        flushCurrentSection()

        if (uuidOccurrences > 1) {
            warnings += ConversionIssue(
                code = "C012",
                severity = ConversionSeverity.WARNING,
                message = "multiple uuid properties in [comment_metadata]; the last non-empty value wins",
            )
        }
        if (emptyUuidSeen && lastNonEmptyUuid == null) {
            warnings += ConversionIssue(
                code = "C013",
                severity = ConversionSeverity.WARNING,
                message = "empty uuid in [comment_metadata]; a new uuid will be generated",
            )
        }

        if (issues.isNotEmpty()) {
            return ConversionResult.Failure(issues)
        }

        val generated = lastNonEmptyUuid == null
        val rawUuid = lastNonEmptyUuid ?: uuidProvider()
        if (rawUuid.isBlank()) {
            return ConversionResult.Failure(
                listOf(
                    ConversionIssue(
                        code = "C010",
                        severity = ConversionSeverity.ERROR,
                        message = "uuid must not be empty",
                    ),
                ),
            )
        }

        val report = ConversionReport(
            commentLinesDropped = commentLinesDropped,
            commentSectionsDropped = commentSectionsDropped,
            metadataSectionsSeen = metadataSectionsSeen,
            uuidGenerated = generated,
            warnings = warnings,
        )
        return ConversionResult.Success(
            value = DecodedUnit(
                id = UnitId(rawUuid),
                document = UnitDocument(sections = sections),
            ),
            report = report,
        )
    }

    private fun splitProperty(line: String): Pair<String, String>? {
        val colon = line.indexOf(':')
        val equals = line.indexOf('=')
        val delimiter = when {
            colon < 0 -> equals
            equals < 0 -> colon
            else -> minOf(colon, equals)
        }
        if (delimiter < 0) return null
        return line.substring(0, delimiter).trim() to line.substring(delimiter + 1).trim()
    }

    private enum class Mode { NORMAL, COMMENT, METADATA }

    private class MutableSection(val id: Long, val name: String) {
        val properties: MutableList<UnitProperty> = mutableListOf()
    }
}
