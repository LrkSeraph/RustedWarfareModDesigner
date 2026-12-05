package lrk.app.rw.mod.designer.ui.components.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.data.normalizePathInput
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.viewmodel.WorkspaceViewModel
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_browse
import rustedwarfaremoddesigner.composeapp.generated.resources.action_cancel
import rustedwarfaremoddesigner.composeapp.generated.resources.action_export
import rustedwarfaremoddesigner.composeapp.generated.resources.export_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.export_path
import rustedwarfaremoddesigner.composeapp.generated.resources.export_title
import rustedwarfaremoddesigner.composeapp.generated.resources.exporting
import rustedwarfaremoddesigner.composeapp.generated.resources.export_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_export_path_required
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_path_invalid
import rustedwarfaremoddesigner.composeapp.generated.resources.select_export_file
import java.io.File
import java.nio.file.Path

@Composable
fun ExportRwmodDialog(
    services: AppServices,
    workspace: WorkspaceViewModel,
    onDismiss: () -> Unit,
    onExported: () -> Unit,
) {
    var target by remember { mutableStateOf(workspace.suggestedExportPath()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pickerTitle = stringResource(Res.string.select_export_file)
    val exportPathRequired = stringResource(Res.string.validation_export_path_required)
    val exportFailed = stringResource(Res.string.export_failed)
    val pathInvalid = stringResource(Res.string.validation_path_invalid)

    fun export() {
        if (busy) return
        if (target.isBlank()) {
            message = exportPathRequired
            return
        }
        busy = true
        message = null
        scope.launch {
            val targetPath = runCatching { Path.of(target.normalizePathInput()) }.getOrNull()
            if (targetPath == null) {
                busy = false
                message = pathInvalid
                return@launch
            }
            val result = workspace.exportRwmod(targetPath)
            busy = false
            result.onSuccess {
                onExported()
            }.onFailure { error ->
                message = error.message ?: exportFailed
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.export_title)) },
        confirmButton = {
            Button(onClick = ::export, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (busy) stringResource(Res.string.exporting) else stringResource(Res.string.action_export))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it; message = null },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.export_path)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            services.picker.pickSaveFile(
                                title = pickerTitle,
                                defaultFileName = File(target.normalizePathInput()).name.ifBlank { "mod.rwmod" },
                                extension = "rwmod",
                                initialPath = File(target.normalizePathInput()).parent,
                            )?.let { target = it.toAbsolutePath().toString() }
                        }
                    }) { Text(stringResource(Res.string.action_browse)) }
                }
                message?.let {
                    Text(
                        text = "${stringResource(Res.string.export_failed)}: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}
