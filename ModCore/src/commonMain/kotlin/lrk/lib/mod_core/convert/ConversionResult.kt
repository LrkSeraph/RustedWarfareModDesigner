package lrk.lib.mod_core.convert

enum class ConversionSeverity { ERROR, WARNING }

data class ConversionIssue(
    val code: String,
    val severity: ConversionSeverity,
    val message: String,
    val line: Int? = null,
    val path: String? = null
)

data class ConversionReport(
    val commentLinesDropped: Int = 0,
    val commentSectionsDropped: Int = 0,
    val metadataSectionsSeen: Int = 0,
    val uuidGenerated: Boolean = false,
    val warnings: List<ConversionIssue> = emptyList()
)

sealed interface ConversionResult<out T> {
    data class Success<T>(
        val value: T,
        val report: ConversionReport = ConversionReport()
    ) : ConversionResult<T>

    data class Failure(
        val issues: List<ConversionIssue>
    ) : ConversionResult<Nothing>
}
