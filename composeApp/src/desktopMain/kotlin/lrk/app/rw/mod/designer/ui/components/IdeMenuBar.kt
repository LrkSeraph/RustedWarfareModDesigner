package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.viewmodel.SaveState
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.app_name
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_about
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_close_project
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_exit
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_export_rwmod
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_file
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_help
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_import_rwmod
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_open_project
import rustedwarfaremoddesigner.composeapp.generated.resources.menu_save
import rustedwarfaremoddesigner.composeapp.generated.resources.save_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.saved
import rustedwarfaremoddesigner.composeapp.generated.resources.saving
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IdeMenuBar(
    projectTitle: String,
    canUseProject: Boolean,
    saveState: SaveState,
    onOpenProject: () -> Unit,
    onSave: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onCloseProject: () -> Unit,
    onExit: () -> Unit,
    onAbout: () -> Unit,
) {
    var fileExpanded by remember { mutableStateOf(false) }
    var helpExpanded by remember { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 1.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().height(Dimens.MenuBarHeight).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.PrecisionManufacturing,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.app_name),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(18.dp))

            Box {
                TextButton(
                    onClick = { fileExpanded = true },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(stringResource(Res.string.menu_file))
                }
                DropdownMenu(expanded = fileExpanded, onDismissRequest = { fileExpanded = false }) {
                    MenuEntry(
                        label = stringResource(Res.string.menu_open_project),
                        shortcut = "Ctrl+O",
                        icon = { Icon(Icons.Outlined.FolderOpen, null) },
                        onClick = { fileExpanded = false; onOpenProject() },
                    )
                    MenuEntry(
                        label = stringResource(Res.string.menu_save),
                        shortcut = "Ctrl+S",
                        enabled = canUseProject,
                        icon = { Icon(Icons.Outlined.Save, null) },
                        onClick = { fileExpanded = false; onSave() },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    MenuEntry(
                        label = stringResource(Res.string.menu_import_rwmod),
                        enabled = canUseProject,
                        icon = { Icon(Icons.Outlined.Upload, null) },
                        onClick = { fileExpanded = false; onImport() },
                    )
                    MenuEntry(
                        label = stringResource(Res.string.menu_export_rwmod),
                        enabled = canUseProject,
                        icon = { Icon(Icons.Outlined.Download, null) },
                        onClick = { fileExpanded = false; onExport() },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    MenuEntry(
                        label = stringResource(Res.string.menu_close_project),
                        enabled = canUseProject,
                        icon = { Icon(Icons.Outlined.Close, null) },
                        onClick = { fileExpanded = false; onCloseProject() },
                    )
                    MenuEntry(
                        label = stringResource(Res.string.menu_exit),
                        icon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
                        onClick = { fileExpanded = false; onExit() },
                    )
                }
            }

            Box {
                TextButton(
                    onClick = { helpExpanded = true },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(stringResource(Res.string.menu_help))
                }
                DropdownMenu(expanded = helpExpanded, onDismissRequest = { helpExpanded = false }) {
                    MenuEntry(
                        label = stringResource(Res.string.menu_about),
                        icon = { Icon(Icons.Outlined.Info, null) },
                        onClick = { helpExpanded = false; onAbout() },
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Text(
                text = projectTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(12.dp))
            SaveIndicator(saveState)
        }
    }
}

@Composable
private fun SaveIndicator(saveState: SaveState) {
    val text = when (saveState) {
        SaveState.Idle -> ""
        SaveState.Saving -> stringResource(Res.string.saving)
        is SaveState.Saved -> "${stringResource(Res.string.saved)} ${
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(saveState.atMillis))
        }"

        is SaveState.Failed -> stringResource(Res.string.save_failed)
    }
    if (text.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(
                color = if (saveState is SaveState.Failed) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = MaterialTheme.shapes.small,
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (saveState is SaveState.Failed) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun MenuEntry(
    label: String,
    onClick: () -> Unit,
    icon: @Composable (() -> Unit)? = null,
    shortcut: String? = null,
    enabled: Boolean = true,
) {
    DropdownMenuItem(
        enabled = enabled,
        text = {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f))
                if (shortcut != null) {
                    Spacer(Modifier.width(24.dp))
                    Text(
                        text = shortcut,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        leadingIcon = icon,
        onClick = onClick,
    )
}
