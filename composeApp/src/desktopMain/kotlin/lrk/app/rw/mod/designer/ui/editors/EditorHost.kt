package lrk.app.rw.mod.designer.ui.editors

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import lrk.app.rw.mod.designer.model.DocumentKey
import lrk.app.rw.mod.designer.ui.components.FileDropOverlay
import lrk.app.rw.mod.designer.ui.components.rememberFileDropTarget
import lrk.app.rw.mod.designer.viewmodel.WorkspaceState
import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.io.ProjectStorage
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.drop_resource_hint
import rustedwarfaremoddesigner.composeapp.generated.resources.unloaded_unit_warning
import java.nio.file.Files
import java.nio.file.Path

/**
 * Maps the active [DocumentKey] to its editor page.
 *
 * Adding a file type: extend `ProjectFileClassifier` and add a branch here. The
 * host never reads or owns document content; it passes the canonical state and
 * callbacks down.
 */
@Composable
fun EditorHost(
    state: WorkspaceState,
    root: Path,
    onUnitChange: (UnitId, UnitDocument) -> Unit,
    onModInfoChange: (ModInfo) -> Unit,
    onTextChange: (ProjectPath, String) -> Unit,
    onSave: (DocumentKey) -> Unit,
    onResourceDrop: (List<Path>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = state.active ?: return
    val dropTarget = rememberFileDropTarget(onResourceDrop)
    Box(modifier = modifier.fillMaxSize().then(dropTarget.modifier)) {
        key(active) {
            EditorHostContent(
                state = state,
                root = root,
                active = active,
                onUnitChange = onUnitChange,
                onModInfoChange = onModInfoChange,
                onTextChange = onTextChange,
                onSave = onSave,
                modifier = Modifier.fillMaxSize(),
            )
        }
        FileDropOverlay(
            visible = dropTarget.active,
            text = stringResource(Res.string.drop_resource_hint),
        )
    }
}

@Composable
private fun EditorHostContent(
    state: WorkspaceState,
    root: Path,
    active: DocumentKey,
    onUnitChange: (UnitId, UnitDocument) -> Unit,
    onModInfoChange: (ModInfo) -> Unit,
    onTextChange: (ProjectPath, String) -> Unit,
    onSave: (DocumentKey) -> Unit,
    modifier: Modifier,
) {
    when (active) {
        is DocumentKey.Unit -> {
            val unit = state.project.unit(active.id)
            if (unit != null) {
                Row(modifier = modifier.fillMaxSize()) {
                    UnitPreviewPane(
                        unit = unit,
                        projectRoot = root,
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                    VerticalDivider(modifier = Modifier.fillMaxSize().weight(0.002f))
                    UnitEditorPage(
                        unit = unit,
                        projectPaths = state.project.entries.keys.toSet(),
                        targetVersion = state.project.info.targetVersion,
                        onDocumentChange = { document -> onUnitChange(active.id, document) },
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                }
            }
        }

        is DocumentKey.File -> {
            val path = active.path
            val kind = ProjectFileClassifier.classify(path)
            val unloaded = state.project.entry(path) is ProjectEntry.UnloadedUnit
            when {
                unloaded -> TextEditorPage(
                    text = state.textBuffers[path].orEmpty(),
                    onChange = { onTextChange(path, it) },
                    onSave = { onSave(active) },
                    dirty = state.isDirty(active),
                    title = path.name,
                    warning = stringResource(Res.string.unloaded_unit_warning),
                    modifier = modifier.fillMaxSize(),
                )

                kind == ProjectFileKind.MOD_INFO -> ModInfoEditorPage(
                    info = state.project.info,
                    onChange = onModInfoChange,
                    onSave = { onSave(active) },
                    dirty = state.isDirty(active),
                    modifier = modifier.fillMaxSize(),
                )

                kind == ProjectFileKind.README || kind == ProjectFileKind.TEXT ||
                    kind == ProjectFileKind.UNIT_JSON -> TextEditorPage(
                    text = state.textBuffers[path].orEmpty(),
                    onChange = { onTextChange(path, it) },
                    onSave = { onSave(active) },
                    dirty = state.isDirty(active),
                    title = path.name,
                    modifier = modifier.fillMaxSize(),
                )

                kind == ProjectFileKind.IMAGE -> ImagePreviewPage(
                    projectRoot = root,
                    path = path,
                    modifier = modifier.fillMaxSize(),
                )

                else -> UnsupportedEditorPage(
                    relativePath = path.value,
                    kind = kind,
                    sizeBytes = runCatching {
                        Files.size(ProjectStorage.resolve(root, path))
                    }.getOrDefault(0L),
                    modifier = modifier.fillMaxSize(),
                )
            }
        }
    }
}
