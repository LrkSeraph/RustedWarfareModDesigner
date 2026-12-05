package lrk.app.rw.mod.designer.ui.stages

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.model.FileNode
import lrk.app.rw.mod.designer.model.FileTreeAction
import lrk.app.rw.mod.designer.ui.components.DocumentTabStrip
import lrk.app.rw.mod.designer.ui.components.EmptyDocumentPane
import lrk.app.rw.mod.designer.ui.components.FileTreePane
import lrk.app.rw.mod.designer.ui.components.IdeMenuBar
import lrk.app.rw.mod.designer.ui.components.StatusBar
import lrk.app.rw.mod.designer.ui.components.dialogs.AboutDialog
import lrk.app.rw.mod.designer.ui.components.dialogs.ConfirmDialog
import lrk.app.rw.mod.designer.ui.components.dialogs.ExportRwmodDialog
import lrk.app.rw.mod.designer.ui.components.dialogs.ImportRwmodDialog
import lrk.app.rw.mod.designer.ui.components.dialogs.TextInputDialog
import lrk.app.rw.mod.designer.ui.editors.EditorHost
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.viewmodel.ResourceImportResult
import lrk.app.rw.mod.designer.viewmodel.ResourceRejectReason
import lrk.app.rw.mod.designer.viewmodel.WorkspaceViewModel
import lrk.app.rw.mod.designer.viewmodel.activeTab
import lrk.app.rw.mod.designer.viewmodel.tabs
import lrk.app.rw.mod.designer.viewmodel.tree
import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.model.ProjectPath
import java.awt.Cursor
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_cancel
import rustedwarfaremoddesigner.composeapp.generated.resources.action_confirm
import rustedwarfaremoddesigner.composeapp.generated.resources.action_delete
import rustedwarfaremoddesigner.composeapp.generated.resources.action_rename
import rustedwarfaremoddesigner.composeapp.generated.resources.back_to_intro
import rustedwarfaremoddesigner.composeapp.generated.resources.close_dirty_message
import rustedwarfaremoddesigner.composeapp.generated.resources.close_dirty_title
import rustedwarfaremoddesigner.composeapp.generated.resources.delete_message
import rustedwarfaremoddesigner.composeapp.generated.resources.delete_title
import rustedwarfaremoddesigner.composeapp.generated.resources.action_discard
import rustedwarfaremoddesigner.composeapp.generated.resources.export_success_message
import rustedwarfaremoddesigner.composeapp.generated.resources.folder_name
import rustedwarfaremoddesigner.composeapp.generated.resources.loading_project
import rustedwarfaremoddesigner.composeapp.generated.resources.new_folder_title
import rustedwarfaremoddesigner.composeapp.generated.resources.new_name
import rustedwarfaremoddesigner.composeapp.generated.resources.new_unit_title
import rustedwarfaremoddesigner.composeapp.generated.resources.project_load_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.project_load_failed_hint
import rustedwarfaremoddesigner.composeapp.generated.resources.rename_title
import rustedwarfaremoddesigner.composeapp.generated.resources.resize_file_tree
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_conversion_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_converted
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_invalid_name
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_unsupported
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_unsupported_tree
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_import_wrong_directory
import rustedwarfaremoddesigner.composeapp.generated.resources.resource_imported
import rustedwarfaremoddesigner.composeapp.generated.resources.retry_load
import rustedwarfaremoddesigner.composeapp.generated.resources.save_and_close
import rustedwarfaremoddesigner.composeapp.generated.resources.select_project_directory
import rustedwarfaremoddesigner.composeapp.generated.resources.unit_display_name
import org.jetbrains.compose.resources.getString
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun WorkspaceStage(
    services: AppServices,
    viewModel: WorkspaceViewModel,
    onOpenProject: (String) -> Unit,
    onCloseProject: () -> Unit,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val tabs = state.tabs()
    val activeTab = state.activeTab()
    val tree = state.tree()
    // Screenshot/debug hook: open a unit immediately after the project loads.
    val autoOpenUnit = remember {
        System.getenv("RWMD_OPEN_UNIT")?.takeIf { it.isNotBlank() }?.let(ProjectPath::parse)
    }
    var autoOpened by remember { mutableStateOf(false) }
    LaunchedEffect(state.project, autoOpenUnit) {
        val path = autoOpenUnit
        if (!autoOpened && path != null && state.project.entries.containsKey(path)) {
            autoOpened = true
            viewModel.session.openDocument(path)
        }
    }

    var showAbout by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileNode?>(null) }
    var deleteTarget by remember { mutableStateOf<FileNode?>(null) }
    var newUnitParent by remember { mutableStateOf<FileNode?>(null) }
    var newFolderParent by remember { mutableStateOf<FileNode?>(null) }
    var treeFraction by remember { mutableFloatStateOf(Dimens.FileTreeDefaultFraction) }
    val openProjectTitle = stringResource(Res.string.select_project_directory)
    val exportSuccessMessage = stringResource(Res.string.export_success_message)

    fun saveCurrent() {
        val key = activeTab?.key
        if (key == null) {
            viewModel.session.saveNow()
        } else {
            scope.launch { viewModel.session.saveKey(key) }
        }
    }

    suspend fun reportImportResult(result: ResourceImportResult, allowIni: Boolean = false) {
        result.added.forEach { path ->
            viewModel.session.showMessage(getString(Res.string.resource_imported, path.value))
        }
        result.converted.forEach { path ->
            viewModel.session.showMessage(getString(Res.string.resource_import_converted, path.value))
        }
        result.rejected.forEach { rejected ->
            val message = when (rejected.reason) {
                ResourceRejectReason.UNSUPPORTED -> if (allowIni) {
                    getString(Res.string.resource_import_unsupported_tree)
                } else {
                    getString(Res.string.resource_import_unsupported)
                }

                ResourceRejectReason.INVALID_NAME ->
                    getString(Res.string.resource_import_invalid_name, rejected.name)

                ResourceRejectReason.COPY_FAILED ->
                    getString(
                        Res.string.resource_import_failed,
                        rejected.name,
                        rejected.detail.orEmpty(),
                    )

                ResourceRejectReason.CONVERSION_FAILED ->
                    getString(
                        Res.string.resource_import_conversion_failed,
                        rejected.name,
                        rejected.detail.orEmpty(),
                    )

                ResourceRejectReason.WRONG_DIRECTORY ->
                    getString(Res.string.resource_import_wrong_directory, rejected.name)
            }
            viewModel.session.showMessage(message)
        }
    }

    fun openProjectPicker() {
        scope.launch {
            val picked = services.picker.pickDirectory(openProjectTitle)
            if (picked != null) {
                viewModel.flushSave()
                onOpenProject(picked.toAbsolutePath().toString())
            }
        }
    }

    fun closeProject() {
        scope.launch {
            viewModel.flushSave()
            onCloseProject()
        }
    }

    val hasModInfo = state.project.entries.keys.any { ProjectFileClassifier.isModInfo(it) }
    val hasReadme = state.project.entries.keys.any { ProjectFileClassifier.isRootReadme(it) }
    val modInfoPath = state.project.entries.keys.firstOrNull { ProjectFileClassifier.isModInfo(it) }
    val readmePath = state.project.entries.keys.firstOrNull { ProjectFileClassifier.isRootReadme(it) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed)) {
                    when (event.key) {
                        Key.S -> {
                            saveCurrent()
                            true
                        }

                        Key.W -> {
                            activeTab?.let { viewModel.requestCloseTab(it) }
                            true
                        }

                        Key.O -> {
                            openProjectPicker()
                            true
                        }

                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                IdeMenuBar(
                    projectTitle = state.project.info.title.ifBlank {
                        state.root.fileName?.toString().orEmpty()
                    },
                    canUseProject = !state.loading && state.loadError == null,
                    saveState = state.save,
                    onOpenProject = ::openProjectPicker,
                    onSave = ::saveCurrent,
                    onImport = { showImport = true },
                    onExport = { showExport = true },
                    onCloseProject = ::closeProject,
                    onExit = {
                        scope.launch {
                            viewModel.flushSave()
                            onExit()
                        }
                    },
                    onAbout = { showAbout = true },
                )
                HorizontalDivider()

                when {
                    state.loading -> Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(Res.string.loading_project),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    state.loadError != null -> Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(Res.string.project_load_failed),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.loadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(Res.string.project_load_failed_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = viewModel.session::load) {
                                    Text(stringResource(Res.string.retry_load))
                                }
                                OutlinedButton(onClick = onCloseProject) {
                                    Text(stringResource(Res.string.back_to_intro))
                                }
                            }
                        }
                    }

                    else -> BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val widthPx = with(LocalDensity.current) {
                            maxWidth.toPx().coerceAtLeast(1f)
                        }
                        val treeWidth = maxWidth * treeFraction
                        Row(modifier = Modifier.fillMaxSize()) {
                            FileTreePane(
                                projectName = state.project.info.title.ifBlank {
                                    state.root.fileName?.toString().orEmpty()
                                },
                                nodes = tree,
                                expandedPaths = state.expandedPaths.map { it.value }.toSet(),
                                selectedPath = state.selectedPath?.value,
                                onToggle = { path -> viewModel.session.toggleExpanded(ProjectPath.require(path)) },
                                onSelect = { node -> viewModel.session.select(node.path) },
                                onOpen = { node ->
                                    if (node.isDirectory) {
                                        viewModel.session.toggleExpanded(node.path)
                                    } else {
                                        viewModel.session.openDocument(node.path)
                                    }
                                },
                                onAction = { action, node ->
                                    when (action) {
                                        FileTreeAction.OPEN -> viewModel.session.openDocument(node.path)
                                        FileTreeAction.NEW_UNIT -> newUnitParent = node
                                        FileTreeAction.NEW_FOLDER -> newFolderParent = node
                                        FileTreeAction.RENAME -> renameTarget = node
                                        FileTreeAction.DELETE -> deleteTarget = node
                                        FileTreeAction.REFRESH -> viewModel.session.refresh()
                                        FileTreeAction.COPY_PATH -> copyToClipboard(node.path.value)
                                    }
                                },
                                onRefresh = viewModel.session::refresh,
                                onDropFiles = { files, targetDirectory ->
                                    scope.launch {
                                        reportImportResult(
                                            viewModel.importDroppedFiles(files, targetDirectory),
                                            allowIni = true,
                                        )
                                    }
                                },
                                modifier = Modifier.width(treeWidth).fillMaxHeight(),
                            )
                            FileTreeSplitHandle(
                                onDrag = { delta ->
                                    treeFraction = (treeFraction + delta / widthPx).coerceIn(
                                        Dimens.FileTreeMinFraction,
                                        Dimens.FileTreeMaxFraction,
                                    )
                                },
                            )
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (tabs.isNotEmpty()) {
                                    DocumentTabStrip(
                                        tabs = tabs,
                                        activeKey = state.active,
                                        onSelect = viewModel.session::setActive,
                                        onClose = { key ->
                                            tabs.firstOrNull { it.key == key }?.let(viewModel::requestCloseTab)
                                        },
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    if (activeTab == null) {
                                        EmptyDocumentPane(
                                            hasModInfo = hasModInfo,
                                            hasReadme = hasReadme,
                                            onOpenModInfo = { modInfoPath?.let(viewModel.session::openDocument) },
                                            onOpenReadme = { readmePath?.let(viewModel.session::openDocument) },
                                        )
                                    } else {
                                        EditorHost(
                                            state = state,
                                            root = state.root,
                                            onUnitChange = { id, document ->
                                                viewModel.session.editUnit(id) { document }
                                            },
                                            onModInfoChange = { info ->
                                                viewModel.session.editModInfo { info }
                                            },
                                            onTextChange = viewModel.session::editText,
                                            onSave = { key -> scope.launch { viewModel.session.saveKey(key) } },
                                            onResourceDrop = { files ->
                                                scope.launch {
                                                    reportImportResult(viewModel.importResources(files))
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                StatusBar(
                    projectPath = state.root.toString(),
                    unitCount = state.project.units.size,
                    documentLabel = activeTab?.title,
                    saveState = state.save,
                )
            }

            SnackbarHost(
                hostState = viewModel.snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp),
            )
        }
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
    if (showImport) {
        ImportRwmodDialog(
            services = services,
            workspace = viewModel,
            onDismiss = { showImport = false },
            onImported = { path ->
                showImport = false
                scope.launch {
                    viewModel.flushSave()
                    onOpenProject(path)
                }
            },
        )
    }
    if (showExport) {
        ExportRwmodDialog(
            services = services,
            workspace = viewModel,
            onDismiss = { showExport = false },
            onExported = {
                showExport = false
                viewModel.session.showMessage(exportSuccessMessage)
            },
        )
    }

    renameTarget?.let { node ->
        TextInputDialog(
            title = stringResource(Res.string.rename_title),
            label = stringResource(Res.string.new_name),
            initialValue = node.name,
            confirmLabel = stringResource(Res.string.action_rename),
            onDismiss = { renameTarget = null },
            onConfirm = {
                viewModel.session.renamePath(node.path, it, node.isDirectory)
                renameTarget = null
            },
        )
    }
    deleteTarget?.let { node ->
        ConfirmDialog(
            title = stringResource(Res.string.delete_title),
            message = stringResource(Res.string.delete_message),
            confirmLabel = stringResource(Res.string.action_delete),
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                viewModel.session.deletePath(node.path)
                deleteTarget = null
            },
        )
    }
    newUnitParent?.let { node ->
        TextInputDialog(
            title = stringResource(Res.string.new_unit_title),
            label = stringResource(Res.string.unit_display_name),
            initialValue = "",
            confirmLabel = stringResource(Res.string.action_confirm),
            onDismiss = { newUnitParent = null },
            onConfirm = { name ->
                viewModel.session.addUnit(node.path, name)
                newUnitParent = null
            },
        )
    }
    newFolderParent?.let { node ->
        TextInputDialog(
            title = stringResource(Res.string.new_folder_title),
            label = stringResource(Res.string.folder_name),
            initialValue = "new-folder",
            confirmLabel = stringResource(Res.string.action_confirm),
            onDismiss = { newFolderParent = null },
            onConfirm = { name ->
                viewModel.session.createFolder(node.path, name)
                newFolderParent = null
            },
        )
    }

    viewModel.closeTabRequest?.let { tab ->
        AlertDialog(
            onDismissRequest = viewModel::cancelCloseDirtyTab,
            title = { Text(stringResource(Res.string.close_dirty_title)) },
            text = {
                Text(
                    "${stringResource(Res.string.close_dirty_message)}\n${tab.title}",
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmCloseDirtyTab(save = true) }) {
                    Text(stringResource(Res.string.save_and_close))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.confirmCloseDirtyTab(save = false) }) {
                        Text(stringResource(Res.string.action_discard))
                    }
                    TextButton(onClick = viewModel::cancelCloseDirtyTab) {
                        Text(stringResource(Res.string.action_cancel))
                    }
                }
            },
        )
    }
}

@Composable
private fun FileTreeSplitHandle(onDrag: (Float) -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val resizeLabel = stringResource(Res.string.resize_file_tree)
    val hovered by interactionSource.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    val active = hovered || dragging
    val dragState = rememberDraggableState { delta -> onDrag(delta) }

    Box(
        modifier = Modifier
            .width(Dimens.SplitHandleWidth)
            .fillMaxHeight()
            .background(
                if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
            )
            .semantics { contentDescription = resizeLabel }
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)))
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = { dragging = true },
                onDragStopped = { dragging = false },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(if (active) 2.dp else 1.dp)
                .fillMaxHeight()
                .background(
                    if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
        )
    }
}

private fun copyToClipboard(text: String) {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
}
