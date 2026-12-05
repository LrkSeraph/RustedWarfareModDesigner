package lrk.app.rw.mod.designer.viewmodel

import lrk.app.rw.mod.designer.model.FileNode
import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.model.ProjectLayout
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Path

/** External files accepted by the file tree drop target. */
enum class DroppedFileKind {
    /** A legacy Rusted Warfare unit `.ini`; converted to JSON IR before writing. */
    UNIT_INI,
    IMAGE,
    AUDIO,
}

/**
 * Pure drop policy shared by the file-tree UI and [ProjectSession].
 *
 * The UI uses [accepts] for hover feedback and [directoryFor] to derive a row's
 * destination; the session re-resolves [destinationFor] before touching disk.
 * Keeping the rules here means the two layers cannot drift apart.
 *
 * Routing:
 * - dropping on empty tree space (no row) auto-routes by type to `units/`,
 *   `images/` or `audio/`;
 * - dropping on a row targets that directory (`file` rows use their parent);
 * - images/audio keep the hovered directory;
 * - INI units are only representable below `units/`, so other directories reject
 *   them instead of silently moving them somewhere else.
 */
object FileDropPolicy {
    const val UNIT_INI_EXTENSION: String = "ini"

    val UNITS_DIRECTORY: ProjectPath = ProjectLayout.UNITS_PATH
    val IMAGES_DIRECTORY: ProjectPath = ProjectPath.require(ProjectLayout.IMAGES_DIR)
    val AUDIO_DIRECTORY: ProjectPath = ProjectPath.require(ProjectLayout.AUDIO_DIR)

    fun kindOf(source: Path): DroppedFileKind? {
        val name = source.fileName?.toString() ?: return null
        return kindOfName(name)
    }

    fun kindOfName(name: String): DroppedFileKind? {
        val extension = name.substringAfterLast('.', "").lowercase()
        return when {
            extension == UNIT_INI_EXTENSION -> DroppedFileKind.UNIT_INI
            extension in ProjectFileClassifier.IMAGE_EXTENSIONS -> DroppedFileKind.IMAGE
            extension in ProjectFileClassifier.AUDIO_EXTENSIONS -> DroppedFileKind.AUDIO
            else -> null
        }
    }

    /** Destination directory for [kind], or null when [targetDirectory] cannot hold it. */
    fun destinationFor(kind: DroppedFileKind, targetDirectory: ProjectPath?): ProjectPath? {
        return when (kind) {
            DroppedFileKind.UNIT_INI -> when {
                targetDirectory == null || targetDirectory.isRoot -> UNITS_DIRECTORY
                targetDirectory.startsWith(UNITS_DIRECTORY) -> targetDirectory
                else -> null
            }

            DroppedFileKind.IMAGE -> when {
                targetDirectory == null || targetDirectory.isRoot -> IMAGES_DIRECTORY
                else -> targetDirectory
            }

            DroppedFileKind.AUDIO -> when {
                targetDirectory == null || targetDirectory.isRoot -> AUDIO_DIRECTORY
                else -> targetDirectory
            }
        }
    }

    /** Whether at least one dropped file can be placed at [targetDirectory]. */
    fun accepts(sources: List<Path>, targetDirectory: ProjectPath?): Boolean {
        return sources.any { source ->
            val kind = kindOf(source) ?: return@any false
            destinationFor(kind, targetDirectory) != null
        }
    }

    /** Directory represented by a tree row: the row itself or a file's parent. */
    fun directoryFor(node: FileNode): ProjectPath {
        return if (node.isDirectory) node.path else node.path.parent ?: ProjectPath.ROOT
    }
}
