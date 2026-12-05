package lrk.app.rw.mod.designer.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import lrk.lib.mod_core.file.ProjectFileKind

fun documentIcon(kind: ProjectFileKind): ImageVector = when (kind) {
    ProjectFileKind.UNIT_JSON -> Icons.Outlined.PrecisionManufacturing
    ProjectFileKind.MOD_INFO -> Icons.Outlined.Settings
    ProjectFileKind.README, ProjectFileKind.TEXT -> Icons.Outlined.Description
    ProjectFileKind.IMAGE -> Icons.Outlined.Image
    ProjectFileKind.AUDIO -> Icons.Outlined.AudioFile
    ProjectFileKind.BINARY -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

@Composable
fun ProjectFileKindIcon(
    kind: ProjectFileKind,
    modifier: Modifier = Modifier,
) {
    Icon(imageVector = documentIcon(kind), contentDescription = null, modifier = modifier)
}
