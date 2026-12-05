package lrk.lib.mod_core.wire

import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId

/** One unit file decoded together with its identity. */
data class DecodedUnit(
    val id: UnitId,
    val document: UnitDocument,
)

/** Diagnostic emitted while reading or writing a unit JSON file. */
data class UnitJsonIssue(
    val path: String,
    val code: String,
    val message: String,
)

sealed interface UnitDecodeResult {
    data class Success(
        val unit: DecodedUnit,
        val issues: List<UnitJsonIssue> = emptyList(),
    ) : UnitDecodeResult

    data class Failure(
        val issues: List<UnitJsonIssue>,
    ) : UnitDecodeResult
}
