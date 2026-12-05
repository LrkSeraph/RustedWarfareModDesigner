package lrk.app.rw.mod.designer.ui.components.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import lrk.app.rw.mod.designer.ui.components.rememberFileDropTarget
import lrk.app.rw.mod.designer.viewmodel.ImportOutcome
import lrk.app.rw.mod.designer.viewmodel.WorkspaceViewModel
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_browse
import rustedwarfaremoddesigner.composeapp.generated.resources.action_cancel
import rustedwarfaremoddesigner.composeapp.generated.resources.action_import
import rustedwarfaremoddesigner.composeapp.generated.resources.import_drop_hint
import rustedwarfaremoddesigner.composeapp.generated.resources.import_drop_only
import rustedwarfaremoddesigner.composeapp.generated.resources.import_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.import_source
import rustedwarfaremoddesigner.composeapp.generated.resources.import_target_name
import rustedwarfaremoddesigner.composeapp.generated.resources.import_target_parent
import rustedwarfaremoddesigner.composeapp.generated.resources.import_title
import rustedwarfaremoddesigner.composeapp.generated.resources.importing
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_import_required
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_path_invalid
import rustedwarfaremoddesigner.composeapp.generated.resources.select_rwmod_file
import rustedwarfaremoddesigner.composeapp.generated.resources.select_target_directory
import java.nio.file.Path

@Composable
fun ImportRwmodDialog(
    services: AppServices,
    workspace: WorkspaceViewModel,
    initialSource: String? = null,
    onDismiss: () -> Unit,
    onImported: (String) -> Unit,
) {
    var source by remember(initialSource) { mutableStateOf(initialSource.orEmpty()) }
    var targetParent by remember { mutableStateOf(workspace.suggestedImportTargetParent()) }
    var targetName by remember(initialSource) {
        mutableStateOf(
            initialSource
                ?.let { runCatching { Path.of(it).fileName?.toString() }.getOrNull() }
                ?.substringBeforeLast('.')
                .orEmpty(),
        )
    }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var dropError by remember { mutableStateOf<String?>(null) }
    var issues by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val sourcePickerTitle = stringResource(Res.string.select_rwmod_file)
    val targetPickerTitle = stringResource(Res.string.select_target_directory)
    val importRequired = stringResource(Res.string.validation_import_required)
    val pathInvalid = stringResource(Res.string.validation_path_invalid)
    val importDropOnly = stringResource(Res.string.import_drop_only)
    val dropTarget = rememberFileDropTarget { files ->
        val rwmod = files.firstOrNull {
            it.fileName?.toString()?.endsWith(".rwmod", ignoreCase = true) == true
        }
        if (rwmod == null) {
            dropError = importDropOnly
        } else {
            source = rwmod.toAbsolutePath().toString()
            if (targetName.isBlank()) {
                targetName = rwmod.fileName.toString().substringBeforeLast('.')
            }
            dropError = null
        }
    }

    fun startImport() {
        if (busy) return
        val sourcePath = source.normalizePathInput()
        val parentPath = targetParent.normalizePathInput()
        if (sourcePath.isEmpty() || parentPath.isEmpty()) {
            message = importRequired
            return
        }
        if (!sourcePath.endsWith(".rwmod", ignoreCase = true)) {
            dropError = importDropOnly
            return
        }
        dropError = null
        busy = true
        message = null
        issues = emptyList()
        scope.launch {
            val sourceFile = runCatching { Path.of(sourcePath) }.getOrNull()
            val targetDirectory = runCatching { Path.of(parentPath) }.getOrNull()
            if (sourceFile == null || targetDirectory == null) {
                busy = false
                message = pathInvalid
                return@launch
            }
            val outcome = workspace.importRwmod(
                source = sourceFile,
                targetParent = targetDirectory,
                targetName = targetName.ifBlank {
                    sourceFile.fileName.toString().substringBeforeLast('.').ifBlank { "imported-mod" }
                },
            )
            busy = false
            when (outcome) {
                is ImportOutcome.Success -> onImported(outcome.targetPath)
                is ImportOutcome.Failure -> {
                    message = outcome.message
                    issues = outcome.issues
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.import_title)) },
        confirmButton = {
            Button(onClick = ::startImport, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (busy) stringResource(Res.string.importing) else stringResource(Res.string.action_import))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .then(dropTarget.modifier)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .background(
                            if (dropTarget.active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            MaterialTheme.shapes.small,
                        )
                        .border(
                            width = 1.dp,
                            color = if (dropTarget.active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = MaterialTheme.shapes.small,
                        )
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.import_drop_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                dropError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = source,
                        onValueChange = { source = it; message = null; dropError = null },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.import_source)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            services.picker.pickFile(
                                title = sourcePickerTitle,
                                extensions = setOf("rwmod"),
                                initialPath = source.ifBlank { null },
                            )?.let { picked ->
                                source = picked.toAbsolutePath().toString()
                                dropError = null
                                if (targetName.isBlank()) {
                                    targetName = picked.fileName.toString().substringBeforeLast('.')
                                }
                            }
                        }
                    }) { Text(stringResource(Res.string.action_browse)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = targetParent,
                        onValueChange = { targetParent = it; message = null },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.import_target_parent)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            services.picker.pickDirectory(
                                title = targetPickerTitle,
                                initialPath = targetParent.ifBlank { null },
                            )?.let { targetParent = it.toAbsolutePath().toString() }
                        }
                    }) { Text(stringResource(Res.string.action_browse)) }
                }
                OutlinedTextField(
                    value = targetName,
                    onValueChange = { targetName = it; message = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.import_target_name)) },
                    singleLine = true,
                )
                message?.let {
                    Text(
                        text = "${stringResource(Res.string.import_failed)}: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (issues.isNotEmpty()) {
                    Text(
                        text = issues.take(12).joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        },
    )
}
