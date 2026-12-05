package lrk.app.rw.mod.designer.ui.editors

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.lib.mod_core.TargetVersion
import lrk.lib.mod_core.model.ModInfo
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_save
import rustedwarfaremoddesigner.composeapp.generated.resources.mod_info_description
import rustedwarfaremoddesigner.composeapp.generated.resources.mod_info_id
import rustedwarfaremoddesigner.composeapp.generated.resources.mod_info_tags
import rustedwarfaremoddesigner.composeapp.generated.resources.mod_info_title
import rustedwarfaremoddesigner.composeapp.generated.resources.project_min_version
import rustedwarfaremoddesigner.composeapp.generated.resources.required_mods
import rustedwarfaremoddesigner.composeapp.generated.resources.required_mods_message

/**
 * Controlled mod-info form.
 *
 * The canonical value is [info]; every edit produces a new immutable [ModInfo]
 * and is dispatched immediately. The comma-separated tags/required-mod strings
 * are local view state so an intermediate trailing comma does not get dropped.
 */
@Composable
fun ModInfoEditorPage(
    info: ModInfo,
    onChange: (ModInfo) -> Unit,
    onSave: () -> Unit,
    dirty: Boolean,
    modifier: Modifier = Modifier,
) {
    var versionExpanded by remember { mutableStateOf(false) }
    val targetVersion = info.targetVersion
    var tagsText by remember { mutableStateOf(info.tags.joinToString(", ")) }
    var requiredModsText by remember { mutableStateOf(info.requiredMods.joinToString(", ")) }

    // Accept the local comma-separated text while the user types, but follow
    // external model changes (refresh/import) when they no longer match.
    androidx.compose.runtime.LaunchedEffect(info.tags) {
        if (parseList(tagsText) != info.tags) tagsText = info.tags.joinToString(", ")
    }
    androidx.compose.runtime.LaunchedEffect(info.requiredMods) {
        if (parseList(requiredModsText) != info.requiredMods) {
            requiredModsText = info.requiredMods.joinToString(", ")
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(Dimens.PaneHeaderHeight).padding(horizontal = Dimens.PanePadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "mod-info.txt",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onSave, enabled = dirty) {
                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.action_save))
            }
        }
        HorizontalDivider()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(Dimens.PanePadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = info.title,
                onValueChange = { onChange(info.copy(title = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.mod_info_title)) },
                singleLine = true,
            )
            OutlinedTextField(
                value = info.description,
                onValueChange = { onChange(info.copy(description = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.mod_info_description)) },
                minLines = 3,
                maxLines = 6,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { value ->
                        tagsText = value
                        onChange(info.copy(tags = parseList(value)))
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(Res.string.mod_info_tags)) },
                    singleLine = true,
                )
                ExposedDropdownMenuBox(
                    expanded = versionExpanded,
                    onExpandedChange = { versionExpanded = it },
                    modifier = Modifier.weight(1f),
                ) {
                    OutlinedTextField(
                        value = targetVersion.label,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        label = { Text(stringResource(Res.string.project_min_version)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = versionExpanded)
                        },
                        singleLine = true,
                    )
                    ExposedDropdownMenu(
                        expanded = versionExpanded,
                        onDismissRequest = { versionExpanded = false },
                    ) {
                        TargetVersion.entries.forEach { version ->
                            DropdownMenuItem(
                                text = { Text(version.label) },
                                onClick = {
                                    // Keep an imported patch-qualified minVersion
                                    // when the user re-selects its mainline.
                                    if (version != targetVersion) {
                                        onChange(info.copy(minVersion = version.minVersion))
                                    }
                                    versionExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = info.id,
                onValueChange = { onChange(info.copy(id = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.mod_info_id)) },
                singleLine = true,
            )
            if (targetVersion.supportsDependencies) {
                OutlinedTextField(
                    value = requiredModsText,
                    onValueChange = { value ->
                        requiredModsText = value
                        onChange(info.copy(requiredMods = parseList(value)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.required_mods)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = info.requiredModsMessage,
                    onValueChange = { onChange(info.copy(requiredModsMessage = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.required_mods_message)) },
                    singleLine = true,
                )
            }
        }
    }
}

private fun parseList(value: String): List<String> {
    if (value.isBlank()) return emptyList()
    return value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}
