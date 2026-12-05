package lrk.app.rw.mod.designer.ui.stages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.data.normalizePathInput
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.types.ProjectInfo
import lrk.app.rw.mod.designer.ui.components.FileDropOverlay
import lrk.app.rw.mod.designer.ui.components.PoweredByDeepSeek
import lrk.app.rw.mod.designer.ui.components.rememberFileDropTarget
import lrk.app.rw.mod.designer.ui.components.dialogs.CreateProjectDialog
import lrk.app.rw.mod.designer.viewmodel.IntroViewModel
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_create
import rustedwarfaremoddesigner.composeapp.generated.resources.action_open
import rustedwarfaremoddesigner.composeapp.generated.resources.app_name
import rustedwarfaremoddesigner.composeapp.generated.resources.browse_project
import rustedwarfaremoddesigner.composeapp.generated.resources.drop_project_hint
import rustedwarfaremoddesigner.composeapp.generated.resources.drop_project_only
import rustedwarfaremoddesigner.composeapp.generated.resources.intro_subtitle
import rustedwarfaremoddesigner.composeapp.generated.resources.no_recent_projects
import rustedwarfaremoddesigner.composeapp.generated.resources.project_missing
import rustedwarfaremoddesigner.composeapp.generated.resources.recent_projects
import rustedwarfaremoddesigner.composeapp.generated.resources.action_remove
import java.io.File
import java.nio.file.Files

@Composable
fun IntroStage(
    services: AppServices,
    viewModel: IntroViewModel,
    initialMessage: String?,
    onOpenProject: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showMessage by remember(initialMessage) { mutableStateOf(initialMessage) }
    val scope = rememberCoroutineScope()
    val chooseProjectTitle = stringResource(Res.string.browse_project)
    val openLabel = stringResource(Res.string.action_open)
    val createLabel = stringResource(Res.string.action_create)
    val dropHint = stringResource(Res.string.drop_project_hint)
    val projectOnly = stringResource(Res.string.drop_project_only)
    val dropTarget = rememberFileDropTarget { files ->
        val directory = files.firstOrNull { Files.isDirectory(it) }
        if (directory == null) {
            viewModel.showError(projectOnly)
        } else {
            viewModel.openProject(directory.toAbsolutePath().toString(), onOpenProject)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize().then(dropTarget.modifier),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.weight(1.15f).fillMaxSize().padding(48.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PrecisionManufacturing,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = stringResource(Res.string.app_name),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(Res.string.intro_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                    Spacer(Modifier.height(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val picked = services.picker.pickDirectory(chooseProjectTitle)
                                    if (picked != null) {
                                        viewModel.openProject(picked.toAbsolutePath().toString(), onOpenProject)
                                    }
                                }
                            },
                            enabled = !viewModel.busy,
                        ) {
                            if (viewModel.busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(openLabel)
                        }
                        FilledTonalButton(onClick = { showCreateDialog = true }, enabled = !viewModel.busy) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(createLabel)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    PoweredByDeepSeek()
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(32.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(Res.string.recent_projects),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        (showMessage ?: viewModel.errorMessage)?.let { message ->
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = message,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = {
                                        showMessage = null
                                        viewModel.clearError()
                                    }) {
                                        Icon(Icons.Outlined.Close, contentDescription = null)
                                    }
                                }
                            }
                        }
                        if (viewModel.recentProjects.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(Res.string.no_recent_projects),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(viewModel.recentProjects, key = { it.path }) { project ->
                                    RecentProjectCard(
                                        project = project,
                                        exists = viewModel.projectExists(project),
                                        onOpen = {
                                            viewModel.openProject(project.path, onOpenProject)
                                        },
                                        onRemove = { viewModel.removeProject(project) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            FileDropOverlay(visible = dropTarget.active, text = dropHint)
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            services = services,
            viewModel = viewModel,
            onDismiss = {
                showCreateDialog = false
                viewModel.clearError()
            },
            onCreated = { createdPath ->
                showCreateDialog = false
                onOpenProject(createdPath)
            },
        )
    }
}

@Composable
private fun RecentProjectCard(
    project: ProjectInfo,
    exists: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).then(
            if (exists) Modifier.clickable(onClick = onOpen) else Modifier,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = if (exists) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name.ifBlank { File(project.path.normalizePathInput()).name.ifBlank { project.path } },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = project.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!exists) {
                    Text(
                        text = stringResource(Res.string.project_missing),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(Res.string.action_remove),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
