package lrk.lib.mod_core.lint

import lrk.lib.mod_core.TargetVersion
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.ResourceKeys
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitProperty

/**
 * Semantic, non-destructive editor linter.
 *
 * The structural [ModUnitJsonLinter] answers "can this be a unit at all?".
 * This linter answers two narrower editor questions:
 *
 * - does a known scalar property parse as the type declared by the modding
 *   reference?
 * - does an image/audio reference resolve to a file in the current project?
 *
 * Unknown keys, enums and cross-references are deliberately out of scope. A
 * value that looks like an expression is accepted, so the editor never blocks a
 * valid dynamic value it does not understand.
 *
 * Version checks are conservative: the generated table only contains exact keys
 * with a single documented `version_added`. Patch numbers are ignored when
 * comparing mainline targets, but the raw patch version is kept in the
 * diagnostic for the inline message.
 */
object UnitPropertyLinter {
    fun lint(
        document: UnitDocument,
        unitPath: ProjectPath,
        resources: ProjectResourceIndex,
        targetVersion: TargetVersion = TargetVersion.DEFAULT,
    ): UnitLintResult {
        val diagnostics = mutableListOf<UnitLintDiagnostic>()

        document.sections.forEachIndexed { sectionIndex, section ->
            section.properties.forEach { property ->
                diagnostics += lintProperty(property, sectionIndex, unitPath, resources, targetVersion)
            }
        }

        return UnitLintResult(diagnostics)
    }

    private fun lintProperty(
        property: UnitProperty,
        sectionIndex: Int,
        unitPath: ProjectPath,
        resources: ProjectResourceIndex,
        targetVersion: TargetVersion,
    ): List<UnitLintDiagnostic> {
        val value = property.value.trim()
        if (value.isEmpty()) return emptyList()

        val diagnostics = mutableListOf<UnitLintDiagnostic>()
        val addedIn = UnitPropertySchema.addedIn[property.key]
        if (addedIn != null && !targetVersion.supports(addedIn)) {
            diagnostics += UnitLintDiagnostic(
                code = UnitLintCode.PROPERTY_VERSION,
                propertyId = property.id,
                sectionIndex = sectionIndex,
                key = property.key,
                value = value,
                requiredVersion = addedIn,
            )
        }

        val type = UnitPropertySchema.types[property.key]
        if (type != null) {
            if (!PropertyValueFormats.accepts(type, value)) {
                diagnostics += propertyDiagnostic(type, property, sectionIndex, value)
            }
            return diagnostics
        }

        diagnostics += when {
            ResourceKeys.isImageKey(property.key) ->
                resourceDiagnostics(property, sectionIndex, unitPath, resources, ProjectResourceKind.IMAGE)

            ResourceKeys.isAudioKey(property.key) ->
                resourceDiagnostics(property, sectionIndex, unitPath, resources, ProjectResourceKind.AUDIO)

            else -> emptyList()
        }
        return diagnostics
    }

    private fun propertyDiagnostic(
        type: UnitValueType,
        property: UnitProperty,
        sectionIndex: Int,
        value: String,
    ): UnitLintDiagnostic {
        val code = when (type) {
            UnitValueType.INT -> UnitLintCode.TYPE_INT
            UnitValueType.NUMBER -> UnitLintCode.TYPE_NUMBER
            UnitValueType.BOOL -> UnitLintCode.TYPE_BOOL
            UnitValueType.COLOR -> UnitLintCode.TYPE_COLOR
            UnitValueType.PRICE -> UnitLintCode.TYPE_PRICE
        }
        return UnitLintDiagnostic(
            code = code,
            propertyId = property.id,
            sectionIndex = sectionIndex,
            key = property.key,
            value = value,
        )
    }

    private fun resourceDiagnostics(
        property: UnitProperty,
        sectionIndex: Int,
        unitPath: ProjectPath,
        resources: ProjectResourceIndex,
        kind: ProjectResourceKind,
    ): List<UnitLintDiagnostic> {
        if (!looksLikeResourceValue(property.value, kind)) return emptyList()
        val tokens = property.value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        tokens.forEach { token ->
            val lookup = resources.resolve(token, unitPath, kind)
            if (lookup == ResourceLookup.MISSING) {
                return listOf(
                    UnitLintDiagnostic(
                        code = if (kind == ProjectResourceKind.IMAGE) {
                            UnitLintCode.RESOURCE_IMAGE
                        } else {
                            UnitLintCode.RESOURCE_AUDIO
                        },
                        propertyId = property.id,
                        sectionIndex = sectionIndex,
                        key = property.key,
                        value = token,
                    ),
                )
            }
        }
        return emptyList()
    }

    private fun looksLikeResourceValue(value: String, kind: ProjectResourceKind): Boolean {
        val trimmed = value.trim()
        if (trimmed.startsWith("ROOT:", ignoreCase = true) ||
            trimmed.startsWith("CORE:", ignoreCase = true) ||
            trimmed.startsWith("SHARED:", ignoreCase = true) ||
            trimmed.startsWith("CUSTOM:", ignoreCase = true) ||
            trimmed.startsWith("SHADOW:", ignoreCase = true) ||
            trimmed.equals("AUTO", ignoreCase = true) ||
            trimmed.startsWith("AUTO:", ignoreCase = true) ||
            trimmed.equals("NONE", ignoreCase = true)
        ) {
            return true
        }
        if (trimmed.contains('/') || trimmed.contains('\\')) return true
        val lower = trimmed.lowercase()
        return when (kind) {
            ProjectResourceKind.IMAGE -> IMAGE_EXTENSIONS.any { lower.endsWith(".$it") }
            ProjectResourceKind.AUDIO -> AUDIO_EXTENSIONS.any { lower.endsWith(".$it") }
        }
    }

    private val IMAGE_EXTENSIONS = listOf("png", "jpg", "jpeg", "webp", "bmp")
    private val AUDIO_EXTENSIONS = listOf("ogg", "wav", "mp3")
}
