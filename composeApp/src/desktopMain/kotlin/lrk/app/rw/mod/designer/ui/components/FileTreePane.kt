package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.model.FileNode
import lrk.app.rw.mod.designer.model.FileTreeAction
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.viewmodel.FileDropPolicy
import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.model.ProjectPath
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.copy_path
import rustedwarfaremoddesigner.composeapp.generated.resources.drop_tree_hint
import rustedwarfaremoddesigner.composeapp.generated.resources.action_delete
import rustedwarfaremoddesigner.composeapp.generated.resources.file_tree_empty
import rustedwarfaremoddesigner.composeapp.generated.resources.new_folder
import rustedwarfaremoddesigner.composeapp.generated.resources.new_unit
import rustedwarfaremoddesigner.composeapp.generated.resources.action_open
import rustedwarfaremoddesigner.composeapp.generated.resources.action_refresh
import rustedwarfaremoddesigner.composeapp.generated.resources.action_rename
import rustedwarfaremoddesigner.composeapp.generated.resources.workspace_project_files
import java.nio.file.Path

private data class VisibleNode(val node: FileNode, val depth: Int)

@Composable
fun FileTreePane(
    projectName: String,
    nodes: List<FileNode>,
    expandedPaths: Set<String>,
    selectedPath: String?,
    onToggle: (String) -> Unit,
    onSelect: (FileNode) -> Unit,
    onOpen: (FileNode) -> Unit,
    onAction: (FileTreeAction, FileNode) -> Unit,
    onRefresh: () -> Unit,
    onDropFiles: (List<Path>, ProjectPath?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var contextMenuNode by remember { mutableStateOf<FileNode?>(null) }
    var contextMenuPosition by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val visible = remember(nodes, expandedPaths) { flatten(nodes, expandedPaths) }
    val dropTarget = rememberFileTreeDropTarget(targetDirectory = null) { files ->
        onDropFiles(files, null)
    }
    val dropHint = stringResource(Res.string.drop_tree_hint)

    Surface(
        modifier = modifier.then(dropTarget.modifier),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                item("tree-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.workspace_project_files),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(Res.string.action_refresh),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                item("tree-root") {
                    Text(
                        text = projectName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                if (visible.isEmpty()) {
                    item("tree-empty") {
                        Text(
                            text = stringResource(Res.string.file_tree_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                items(
                    count = visible.size,
                    key = { index -> visible[index].node.relativePath },
                ) { index ->
                    val item = visible[index]
                    FileTreeRow(
                        node = item.node,
                        depth = item.depth,
                        expanded = item.node.relativePath in expandedPaths,
                        selected = item.node.relativePath == selectedPath,
                        onToggle = { onToggle(item.node.relativePath) },
                        onSelect = { onSelect(item.node) },
                        onOpen = { onOpen(item.node) },
                        onContextMenu = { localPosition ->
                            contextMenuNode = item.node
                            val rowInfo = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == item.node.relativePath }
                            val rowTop = rowInfo?.offset?.toFloat() ?: 0f
                            contextMenuPosition = Offset(localPosition.x, rowTop + localPosition.y)
                            onSelect(item.node)
                        },
                        onDropFiles = onDropFiles,
                    )
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            )

            FileDropOverlay(visible = dropTarget.active, text = dropHint)

            contextMenuNode?.let { node ->
                val offset = with(density) {
                    DpOffset(
                        x = contextMenuPosition.x.toDp(),
                        y = contextMenuPosition.y.toDp(),
                    )
                }
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { contextMenuNode = null },
                    offset = offset,
                ) {
                    TreeContextMenuContent(
                        node = node,
                        onAction = { action ->
                            contextMenuNode = null
                            onAction(action, node)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TreeContextMenuContent(
    node: FileNode,
    onAction: (FileTreeAction) -> Unit,
) {
    val protected = node.relativePath in setOf("units", "images", "audio", "mod-info.txt")
    val canCreateUnit = node.isDirectory &&
        (node.relativePath == "units" || node.relativePath.startsWith("units/"))

    if (!node.isDirectory) {
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_open)) },
            leadingIcon = { Icon(Icons.Outlined.Description, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.OPEN) },
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_rename)) },
            enabled = !protected,
            leadingIcon = { Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.RENAME) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_delete)) },
            enabled = !protected,
            leadingIcon = { Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.DELETE) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_refresh)) },
            leadingIcon = { Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.REFRESH) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.copy_path)) },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.COPY_PATH) },
        )
    } else {
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.new_unit)) },
            enabled = canCreateUnit,
            leadingIcon = {
                Icon(Icons.Outlined.PrecisionManufacturing, null, modifier = Modifier.size(18.dp))
            },
            onClick = { onAction(FileTreeAction.NEW_UNIT) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.new_folder)) },
            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.NEW_FOLDER) },
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_rename)) },
            enabled = !protected,
            leadingIcon = { Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.RENAME) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_delete)) },
            enabled = !protected,
            leadingIcon = { Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.DELETE) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.action_refresh)) },
            leadingIcon = { Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.REFRESH) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.copy_path)) },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp)) },
            onClick = { onAction(FileTreeAction.COPY_PATH) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun FileTreeRow(
    node: FileNode,
    depth: Int,
    expanded: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onContextMenu: (Offset) -> Unit,
    onDropFiles: (List<Path>, ProjectPath?) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val dropDirectory = remember(node.path, node.isDirectory) { FileDropPolicy.directoryFor(node) }
    val dropTarget = rememberFileTreeDropTarget(
        targetDirectory = dropDirectory,
        captureUnroutableDrops = true,
    ) { files ->
        onDropFiles(files, dropDirectory)
    }
    val background = when {
        dropTarget.active -> MaterialTheme.colorScheme.primaryContainer
        selected -> MaterialTheme.colorScheme.secondaryContainer
        hovered -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> Color.Transparent
    }
    val foreground = if (dropTarget.active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.TreeRowHeight)
            .background(background)
            .then(dropTarget.modifier)
            .hoverable(interactionSource)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary) {
                    val local = event.changes.firstOrNull()?.position ?: Offset.Zero
                    onContextMenu(local)
                    event.changes.forEach { it.consume() }
                }
            }
            .combinedClickable(
                onClick = {
                    onSelect()
                    if (node.isDirectory) onToggle()
                },
                onDoubleClick = {
                    if (node.isDirectory) onToggle() else onOpen()
                },
            )
            .padding(start = 6.dp + Dimens.TreeIndent * depth, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = if (dropTarget.active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                contentDescription = null,
                tint = if (dropTarget.active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(15.dp),
            )
        } else {
            Spacer(Modifier.width(17.dp))
            Icon(
                imageVector = iconFor(node),
                contentDescription = null,
                tint = when {
                    dropTarget.active -> MaterialTheme.colorScheme.onPrimaryContainer
                    node.unloaded -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = node.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (node.unloaded && !dropTarget.active) {
                MaterialTheme.colorScheme.error
            } else {
                foreground
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun iconFor(node: FileNode) = when (node.kind) {
    ProjectFileKind.UNIT_JSON -> Icons.Outlined.PrecisionManufacturing
    ProjectFileKind.MOD_INFO -> Icons.Outlined.Settings
    ProjectFileKind.README, ProjectFileKind.TEXT -> Icons.Outlined.Description
    ProjectFileKind.IMAGE -> Icons.Outlined.Image
    ProjectFileKind.AUDIO -> Icons.Outlined.AudioFile
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

private fun flatten(nodes: List<FileNode>, expandedPaths: Set<String>): List<VisibleNode> {
    val result = mutableListOf<VisibleNode>()
    fun visit(children: List<FileNode>, depth: Int) {
        children.forEach { node ->
            result += VisibleNode(node, depth)
            if (node.isDirectory && node.relativePath in expandedPaths) {
                visit(node.children, depth + 1)
            }
        }
    }
    visit(nodes, 0)
    return result
}
