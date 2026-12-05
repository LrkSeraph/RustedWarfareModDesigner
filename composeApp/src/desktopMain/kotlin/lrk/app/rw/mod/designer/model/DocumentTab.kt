package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.file.ProjectFileKind

/**
 * A derived tab description.
 *
 * It is built from [DocumentKey], [lrk.lib.mod_core.model.ModProject] and the
 * session revision map. It is never stored as a second source of truth.
 */
data class DocumentTab(
    val key: DocumentKey,
    val title: String,
    val kind: ProjectFileKind,
    val dirty: Boolean,
)
