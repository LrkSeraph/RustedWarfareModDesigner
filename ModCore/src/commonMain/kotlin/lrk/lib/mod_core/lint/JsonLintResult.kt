package lrk.lib.mod_core.lint

enum class JsonLintSeverity { ERROR, WARNING, INFO }

enum class JsonLintState { OK, WARN, ERROR }

data class JsonLintDiagnostic(
    val code: String,
    val severity: JsonLintSeverity,
    val path: String,
    val message: String
)

data class JsonLintResult(
    val diagnostics: List<JsonLintDiagnostic>
) {
    val state: JsonLintState
        get() = when {
            diagnostics.any { it.severity == JsonLintSeverity.ERROR } -> JsonLintState.ERROR
            diagnostics.any { it.severity == JsonLintSeverity.WARNING } -> JsonLintState.WARN
            else -> JsonLintState.OK
        }

    val errors: List<JsonLintDiagnostic>
        get() = diagnostics.filter { it.severity == JsonLintSeverity.ERROR }

    val warnings: List<JsonLintDiagnostic>
        get() = diagnostics.filter { it.severity == JsonLintSeverity.WARNING }
}
