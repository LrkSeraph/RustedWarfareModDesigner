@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package lrk.app.rw.mod.designer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.net.URI
import java.nio.file.Path

/** Result of [rememberFileDropTarget]: the modifier plus the hover state. */
class FileDropTargetState internal constructor(
    val active: Boolean,
    val modifier: Modifier,
)

/**
 * Desktop file-drop target for external files and folders.
 *
 * Compose Desktop 1.13 exposes a real AWT-backed `DragAndDropTarget` (the same
 * pipeline used by system file managers); this wrapper only turns the platform
 * file list into [Path]s and tracks whether the translucent overlay is visible.
 */
@Composable
fun rememberFileDropTarget(onFiles: (List<Path>) -> Unit): FileDropTargetState {
    var active by remember { mutableStateOf(false) }
    val currentOnFiles by rememberUpdatedState(onFiles)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                if (event.externalFilesOrNull() != null) active = true
            }

            override fun onExited(event: DragAndDropEvent) {
                active = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                active = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = event.externalFilesOrNull() ?: return false
                active = false
                currentOnFiles(files)
                return true
            }
        }
    }
    val modifier = remember(target) {
        Modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event -> event.externalFilesOrNull() != null },
            target = target,
        )
    }
    return FileDropTargetState(active = active, modifier = modifier)
}

/** Full-window drop affordance. It is intentionally input-transparent. */
@Composable
fun FileDropOverlay(
    visible: Boolean,
    text: String,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxSize(),
        enter = fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.98f),
        exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.98f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

internal fun DragAndDropEvent.externalFilesOrNull(): List<Path>? {
    val files = (dragData() as? DragData.FilesList)?.readFiles() ?: return null
    return files
        .mapNotNull { value ->
            runCatching {
                if (value.startsWith("file:", ignoreCase = true)) {
                    Path.of(URI.create(value))
                } else {
                    Path.of(value)
                }
            }.getOrNull()
        }
        .takeIf { it.isNotEmpty() }
}
