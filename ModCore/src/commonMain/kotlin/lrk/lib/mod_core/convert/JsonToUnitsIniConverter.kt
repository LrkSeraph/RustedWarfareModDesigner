package lrk.lib.mod_core.convert

import lrk.lib.mod_core.wire.DecodedUnit

/**
 * Converts a unit document back into one unit `.ini` file.
 *
 * The converter never filters, sorts or deduplicates content. It only checks that
 * the document can be represented as INI without silently changing semantics.
 */
object JsonToUnitsIniConverter {
    fun convert(unit: DecodedUnit): ConversionResult<String> {
        val errors = mutableListOf<ConversionIssue>()
        val warnings = mutableListOf<ConversionIssue>()

        fun error(code: String, path: String, message: String) {
            errors += ConversionIssue(
                code = code,
                severity = ConversionSeverity.ERROR,
                message = message,
                path = path,
            )
        }

        fun warn(code: String, path: String, message: String) {
            warnings += ConversionIssue(
                code = code,
                severity = ConversionSeverity.WARNING,
                message = message,
                path = path,
            )
        }

        val uuid = unit.id.value.trim()
        if (unit.id.value != uuid) {
            warn("C015", "/uuid", "uuid leading/trailing whitespace was normalized")
        }
        if (uuid.isEmpty()) {
            error("C010", "/uuid", "uuid must not be empty")
        }
        if (uuid.contains('\r') || uuid.contains('\n')) {
            error("C008", "/uuid", "uuid must not contain CR or LF")
        }

        val document = unit.document
        val sections = document.sections.mapIndexed { sectionIndex, section ->
            val sectionPath = "/sections/$sectionIndex"
            val name = section.name.trim()
            if (section.name != name) {
                warn("C015", "$sectionPath/name", "section name leading/trailing whitespace was normalized")
            }
            if (name.isEmpty()) {
                error("C005", "$sectionPath/name", "section name must not be empty")
            }
            if (name.contains('[') || name.contains(']') || name.contains('\r') || name.contains('\n')) {
                error("C006", "$sectionPath/name", "section name must not contain '[', ']', CR or LF")
            }
            if (name.startsWith("comment_")) {
                error("C014", "$sectionPath/name", "comment sections must not appear in JSON IR")
            }

            val properties = section.properties.mapIndexed { propertyIndex, property ->
                val propertyPath = "$sectionPath/properties/$propertyIndex"
                val key = property.key.trim()
                val value = property.value.trim()

                if (property.key != key) {
                    warn("C015", "$propertyPath/key", "property key leading/trailing whitespace was normalized")
                }
                if (property.value != value) {
                    warn("C015", "$propertyPath/value", "property value leading/trailing whitespace was normalized")
                }

                if (key.isEmpty()) {
                    error("C004", "$propertyPath/key", "property key must not be empty")
                }
                if (key.contains(':') || key.contains('=') || key.contains('\r') || key.contains('\n')) {
                    error("C007", "$propertyPath/key", "property key must not contain ':', '=', CR or LF")
                }
                if (key.startsWith("#") || key.startsWith(";") || key.startsWith("[")) {
                    error("C007", "$propertyPath/key", "property key must not start with '#', ';' or '['")
                }
                if (value.contains('\r') || value.contains('\n')) {
                    error("C008", "$propertyPath/value", "property value must not contain CR or LF")
                }

                key to value
            }

            name to properties
        }

        if (errors.isNotEmpty()) {
            return ConversionResult.Failure(errors)
        }

        val output = StringBuilder()
        sections.forEach { (name, properties) ->
            output.append('[').append(name).append("]\n")
            properties.forEach { (key, value) ->
                output.append(key).append(':')
                if (value.isNotEmpty()) output.append(' ').append(value)
                output.append('\n')
            }
            output.append('\n')
        }
        output.append("[comment_metadata]\n")
        output.append("uuid: ").append(uuid).append('\n')

        return ConversionResult.Success(
            value = output.toString(),
            report = ConversionReport(warnings = warnings),
        )
    }
}
