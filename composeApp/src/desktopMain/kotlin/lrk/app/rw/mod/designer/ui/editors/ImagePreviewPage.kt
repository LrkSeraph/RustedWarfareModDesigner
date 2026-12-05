package lrk.app.rw.mod.designer.ui.editors

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.ui.theme.codeTextStyle
import lrk.lib.mod_core.io.ProjectStorage
import lrk.lib.mod_core.model.ProjectPath
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.skia.Image as SkiaImage
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.doc_image_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.file_path
import rustedwarfaremoddesigner.composeapp.generated.resources.file_size
import java.nio.file.Path

private data class ImagePreviewState(
    val loading: Boolean = true,
    val bitmap: ImageBitmap? = null,
    val sizeBytes: Long = 0,
    val error: String? = null,
)

@Composable
fun ImagePreviewPage(
    projectRoot: Path,
    path: ProjectPath,
    modifier: Modifier = Modifier,
) {
    val state by produceState(
        initialValue = ImagePreviewState(),
        key1 = path,
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = ProjectStorage.readBytes(projectRoot, path)
                val bitmap = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                ImagePreviewState(
                    loading = false,
                    bitmap = bitmap,
                    sizeBytes = bytes.size.toLong(),
                    error = null,
                )
            }.getOrElse { error ->
                ImagePreviewState(
                    loading = false,
                    sizeBytes = runCatching { java.nio.file.Files.size(ProjectStorage.resolve(projectRoot, path)) }.getOrDefault(0L),
                    error = error.message ?: "decode failed",
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(Dimens.PaneHeaderHeight).padding(horizontal = Dimens.PanePadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = path.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            state.bitmap?.let { bitmap ->
                Text(
                    text = "${bitmap.width} × ${bitmap.height}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = formatBytes(state.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(Dimens.PanePadding),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
                state.bitmap != null -> Image(
                    bitmap = state.bitmap!!,
                    contentDescription = path.value,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(Res.string.doc_image_failed),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.error?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.PanePadding, vertical = Dimens.SpaceXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.file_path) + ": ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = path.value,
                style = MaterialTheme.codeTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(Res.string.file_size) + ": ${formatBytes(state.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    return String.format("%.1f MB", kb / 1024.0)
}
