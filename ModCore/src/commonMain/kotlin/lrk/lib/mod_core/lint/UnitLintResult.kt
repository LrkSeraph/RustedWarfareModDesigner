package lrk.lib.mod_core.lint

import lrk.lib.mod_core.model.PropertyId

enum class UnitLintSeverity { WARNING, ERROR }

/**
 * Stable semantic diagnostics produced by [UnitPropertyLinter].
 *
 * [value] is the raw property value that failed the check. UI code maps [code]
 * to a localized message; ModCore deliberately does not contain user-facing
 * prose.
 */
data class UnitLintDiagnostic(
    val code: UnitLintCode,
    val propertyId: PropertyId,
    val sectionIndex: Int,
    val key: String,
    val value: String,
    val severity: UnitLintSeverity = UnitLintSeverity.WARNING,
    /** Required version for [UnitLintCode.PROPERTY_VERSION], e.g. `1.15p9`. */
    val requiredVersion: String? = null,
)

enum class UnitLintCode {
    TYPE_INT,
    TYPE_NUMBER,
    TYPE_BOOL,
    TYPE_COLOR,
    TYPE_PRICE,
    RESOURCE_IMAGE,
    RESOURCE_AUDIO,
    PROPERTY_VERSION,
}

data class UnitLintResult(
    val diagnostics: List<UnitLintDiagnostic>,
) {
    val issueCount: Int
        get() = diagnostics.size

    fun byProperty(): Map<PropertyId, List<UnitLintDiagnostic>> = diagnostics.groupBy { it.propertyId }
}
