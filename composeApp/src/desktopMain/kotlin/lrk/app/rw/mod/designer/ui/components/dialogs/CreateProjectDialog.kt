package lrk.app.rw.mod.designer.ui.components.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.model.NewProjectRequest
import lrk.app.rw.mod.designer.viewmodel.IntroViewModel
import lrk.lib.mod_core.TargetVersion
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_browse
import rustedwarfaremoddesigner.composeapp.generated.resources.action_cancel
import rustedwarfaremoddesigner.composeapp.generated.resources.action_create
import rustedwarfaremoddesigner.composeapp.generated.resources.browse_project
import rustedwarfaremoddesigner.composeapp.generated.resources.create_project_title
import rustedwarfaremoddesigner.composeapp.generated.resources.project_description
import rustedwarfaremoddesigner.composeapp.generated.resources.project_min_version
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_project_name_required
import rustedwarfaremoddesigner.composeapp.generated.resources.validation_project_path_required
import rustedwarfaremoddesigner.composeapp.generated.resources.project_name
import rustedwarfaremoddesigner.composeapp.generated.resources.project_path

@Composable
fun CreateProjectDialog(
    services: AppServices,
    viewModel: IntroViewModel,
    onDismiss: () -> Unit,
    onCreated: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var targetVersion by remember { mutableStateOf(TargetVersion.DEFAULT) }
    var versionMenuExpanded by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val chooseProjectTitle = stringResource(Res.string.browse_project)
    val projectNameRequired = stringResource(Res.string.validation_project_name_required)
    val projectPathRequired = stringResource(Res.string.validation_project_path_required)

    LaunchedEffect(viewModel.busy) {
        if (!viewModel.busy) submitting = false
    }

    fun confirm() {
        if (submitting) return
        if (name.isBlank()) {
            localError = projectNameRequired
            return
        }
        if (path.isBlank()) {
            localError = projectPathRequired
            return
        }
        localError = null
        submitting = true
        viewModel.createProject(
            NewProjectRequest(
                name = name.trim(),
                path = path.trim(),
                description = description.trim(),
                minVersion = targetVersion.minVersion,
            ),
        ) { createdPath ->
            submitting = false
            onCreated(createdPath)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(stringResource(Res.string.create_project_title)) },
        confirmButton = {
            Button(onClick = ::confirm, enabled = !submitting) {
                if (submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(Res.string.action_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; localError = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.project_name)) },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = path,
                        onValueChange = { path = it; localError = null },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(Res.string.project_path)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            val picked = services.picker.pickDirectory(
                                title = chooseProjectTitle,
                                initialPath = path.ifBlank { null },
                            )
                            if (picked != null) {
                                path = picked.toAbsolutePath().toString()
                                if (name.isBlank()) name = picked.fileName?.toString().orEmpty()
                            }
                        }
                    }) {
                        Text(stringResource(Res.string.action_browse))
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.project_description)) },
                    minLines = 3,
                    maxLines = 5,
                )
                Box {
                    OutlinedButton(
                        onClick = { versionMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            "${stringResource(Res.string.project_min_version)}: " +
                                targetVersion.label,
                        )
                    }
                    DropdownMenu(
                        expanded = versionMenuExpanded,
                        onDismissRequest = { versionMenuExpanded = false },
                    ) {
                        TargetVersion.entries.forEach { version ->
                            DropdownMenuItem(
                                text = { Text(version.label) },
                                onClick = {
                                    targetVersion = version
                                    versionMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                (localError ?: viewModel.errorMessage)?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
    )
}
