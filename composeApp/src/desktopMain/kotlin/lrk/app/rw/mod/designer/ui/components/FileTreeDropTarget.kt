@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import lrk.app.rw.mod.designer.viewmodel.FileDropPolicy
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Path

/** Result of [rememberFileTreeDropTarget]: the modifier plus the hover state. */
class FileTreeDropTargetState internal constructor(
    val active: Boolean,
    val modifier: Modifier,
)

/**
 * Independent external-file target for the project file tree.
 *
 * Each tree row owns one of these (with its directory as [targetDirectory]) and
 * the tree background owns another with `null`, which auto-routes by file type.
 * Rows pass [captureUnroutableDrops] so a supported file aimed at a directory
 * that cannot hold it is still dropped (and rejected with a message) instead of
 * falling through to the background target. Unsupported files never register.
 *
 * This deliberately does not reuse the editor-wide [rememberFileDropTarget]:
 * the editor keeps its flat images/audio behaviour, while the tree resolves a
 * destination directory and can convert INI units.
 */
@Composable
fun rememberFileTreeDropTarget(
    targetDirectory: ProjectPath?,
    captureUnroutableDrops: Boolean = false,
    onDrop: (List<Path>) -> Unit,
): FileTreeDropTargetState {
    var active by remember { mutableStateOf(false) }
    val currentOnDrop by rememberUpdatedState(onDrop)
    val target = remember(targetDirectory, captureUnroutableDrops) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                if (event.accepts(targetDirectory)) active = true
            }

            override fun onExited(event: DragAndDropEvent) {
                active = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                active = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = event.externalFilesOrNull() ?: return false
                if (!event.hasSupportedFile()) return false
                if (!captureUnroutableDrops && !FileDropPolicy.accepts(files, targetDirectory)) {
                    return false
                }
                active = false
                currentOnDrop(files)
                return true
            }
        }
    }
    val modifier = remember(target, targetDirectory, captureUnroutableDrops) {
        Modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                event.hasSupportedFile() &&
                    (captureUnroutableDrops || event.accepts(targetDirectory))
            },
            target = target,
        )
    }
    return FileTreeDropTargetState(active = active, modifier = modifier)
}

private fun DragAndDropEvent.hasSupportedFile(): Boolean {
    val files = externalFilesOrNull() ?: return false
    return files.any { FileDropPolicy.kindOf(it) != null }
}

private fun DragAndDropEvent.accepts(targetDirectory: ProjectPath?): Boolean {
    val files = externalFilesOrNull() ?: return false
    return FileDropPolicy.accepts(files, targetDirectory)
}
