package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.model.ProjectPath

/**
 * One node of the derived project tree.
 *
 * Only metadata is stored. File content is loaded lazily when a document is
 * opened. [unloaded] marks a unit file that exists on disk but could not be
 * parsed; it stays visible so the user can open the raw text.
 */
data class FileNode(
    val name: String,
    val path: ProjectPath,
    val isDirectory: Boolean,
    val kind: ProjectFileKind? = null,
    val unloaded: Boolean = false,
    val children: List<FileNode> = emptyList(),
) {
    val relativePath: String
        get() = path.value

    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

/** Context-menu actions available on a file tree row. */
enum class FileTreeAction {
    OPEN,
    NEW_UNIT,
    NEW_FOLDER,
    RENAME,
    DELETE,
    REFRESH,
    COPY_PATH,
}
