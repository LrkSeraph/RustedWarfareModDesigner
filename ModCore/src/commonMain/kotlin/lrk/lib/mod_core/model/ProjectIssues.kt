package lrk.lib.mod_core.model

enum class ProjectIssueSeverity { ERROR, WARNING }

/**
 * A non-fatal problem found while loading a project.
 *
 * Loading never silently drops a unit without a diagnostic: a broken unit becomes
 * [ProjectEntry.UnloadedUnit] and the same issue is also listed in
 * [ProjectLoadResult.issues].
 */
data class ProjectIssue(
    val code: String,
    val severity: ProjectIssueSeverity,
    val path: String,
    val message: String,
)

data class ProjectLoadResult(
    val project: ModProject,
    val issues: List<ProjectIssue>,
) {
    val success: Boolean
        get() = issues.none { it.severity == ProjectIssueSeverity.ERROR }
}

/** Stable diagnostic code prefixes used by the loader and builder. */
object ProjectIssueCodes {
    const val ROOT_MISSING = "P001"
    const val MOD_INFO_PARSE = "P002"
    const val MOD_INFO_MISSING = "P003"
    const val UNSAFE_UNIT_PATH = "P004"
    const val UNIT_PARSE = "P005"
    const val DUPLICATE_PATH = "P006"
    const val DUPLICATE_UUID = "P007"
    const val LEGACY_INI = "P008"
    const val UNIT_READ = "P009"
    const val PATH_CONFLICT = "P010"
    const val NOT_A_UNIT = "P011"
    const val INVALID_COMMAND = "P012"
    const val PATH_TYPE_MISMATCH = "P013"
}
