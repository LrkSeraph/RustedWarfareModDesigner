package lrk.app.rw.mod.designer.viewmodel

import lrk.lib.mod_core.model.ProjectPath

enum class ResourceRejectReason {
    UNSUPPORTED,
    INVALID_NAME,
    COPY_FAILED,
    CONVERSION_FAILED,
    WRONG_DIRECTORY,
}

data class RejectedResource(
    val name: String,
    val reason: ResourceRejectReason,
    val detail: String? = null,
)

/**
 * Result of a drop into the editor or the file tree; the UI owns the localized
 * Snackbar text.
 *
 * [added] lists resources copied as-is (images/audio); [converted] lists unit
 * JSON files produced from dropped `.ini` sources. They are reported with
 * different messages because a conversion is more than a copy.
 */
data class ResourceImportResult(
    val added: List<ProjectPath> = emptyList(),
    val converted: List<ProjectPath> = emptyList(),
    val rejected: List<RejectedResource> = emptyList(),
)
