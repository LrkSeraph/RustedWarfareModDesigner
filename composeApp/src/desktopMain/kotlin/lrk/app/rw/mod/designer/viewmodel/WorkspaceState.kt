package lrk.app.rw.mod.designer.viewmodel

import lrk.app.rw.mod.designer.model.DocumentKey
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Path

sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data class Saved(val atMillis: Long) : SaveState
    data class Failed(val message: String) : SaveState
}

/**
 * Per-document revision pair.
 *
 * `dirty` is always `current != saved`. Saving captures `current`; a successful
 * write sets `saved` to that captured revision. Edits made while the write is in
 * flight leave `current > saved`, so they stay dirty.
 */
data class Revision(
    val current: Long = 0L,
    val saved: Long = 0L,
) {
    val dirty: Boolean
        get() = current != saved
}

/**
 * The single source of truth for one open workspace.
 *
 * Unit content lives in [project]; text content lives in [textBuffers]. Tabs,
 * titles, kinds, the tree and dirty indicators are derived from these fields.
 */
data class WorkspaceState(
    val root: Path,
    val project: ModProject = ModProject.EMPTY,
    val open: List<DocumentKey> = emptyList(),
    val active: DocumentKey? = null,
    val selectedPath: ProjectPath? = null,
    val expandedPaths: Set<ProjectPath> = emptySet(),
    val textBuffers: Map<ProjectPath, String> = emptyMap(),
    val revisions: Map<DocumentKey, Revision> = emptyMap(),
    val loading: Boolean = true,
    val loadError: String? = null,
    val issues: List<ProjectIssue> = emptyList(),
    val save: SaveState = SaveState.Idle,
    val busy: Boolean = false,
) {
    val dirtyKeys: Set<DocumentKey>
        get() = revisions.filterValues { it.dirty }.keys

    fun revisionOf(key: DocumentKey): Revision = revisions[key] ?: Revision()

    fun isDirty(key: DocumentKey): Boolean = revisionOf(key).dirty
}
