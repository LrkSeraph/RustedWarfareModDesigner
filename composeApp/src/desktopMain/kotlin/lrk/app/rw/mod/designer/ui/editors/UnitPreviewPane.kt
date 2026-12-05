package lrk.app.rw.mod.designer.ui.editors

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import lrk.app.rw.mod.designer.ui.preview.MapAnchorKind
import lrk.app.rw.mod.designer.ui.preview.MapScene
import lrk.app.rw.mod.designer.ui.preview.PreviewMode
import lrk.app.rw.mod.designer.ui.preview.TeamTintCache
import lrk.app.rw.mod.designer.ui.preview.TerrainKind
import lrk.app.rw.mod.designer.ui.preview.TerrainMap
import lrk.app.rw.mod.designer.ui.preview.TerrainTextures
import lrk.app.rw.mod.designer.ui.preview.UnitPreviewRepository
import lrk.app.rw.mod.designer.ui.preview.UnitPose
import lrk.app.rw.mod.designer.ui.preview.UnitRenderOptions
import lrk.app.rw.mod.designer.ui.preview.UnitRenderer
import lrk.app.rw.mod.designer.ui.preview.UnitVisual
import lrk.app.rw.mod.designer.ui.preview.buildTerrainMap
import lrk.app.rw.mod.designer.ui.preview.drawMapScene
import lrk.app.rw.mod.designer.ui.preview.drawTerrain
import lrk.app.rw.mod.designer.ui.preview.sceneScale
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.lib.mod_core.model.UnitAtPath
import lrk.lib.mod_core.preview.UnitRenderFields
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_frames
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_load_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_loading
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_mode_attack
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_mode_move
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_mode_static
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_pause
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_play
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_reroll
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_unrenderable
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_zoom_in
import rustedwarfaremoddesigner.composeapp.generated.resources.preview_zoom_out
import rustedwarfaremoddesigner.composeapp.generated.resources.unit_preview
import java.nio.file.Path

private const val MIN_MAP_ZOOM = 0.5f
private const val MAX_MAP_ZOOM = 4f

/**
 * Live unit compositor for the editor.
 *
 * Loading is debounced and runs off the UI thread; drawing is a pure Canvas
 * pass over the immutable [UnitVisual]. The pane owns only view state (mode,
 * scene zoom, time), so edits in the property editor become visible without
 * coupling the renderer to `WorkspaceState`. The scene zoom scales the map and
 * the unit together.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun UnitPreviewPane(
    unit: UnitAtPath,
    projectRoot: Path,
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(PreviewMode.STATIC) }
    var terrainSeed by remember(unit.path) { mutableIntStateOf(unit.path.value.hashCode()) }
    // Scene zoom: the map and the unit are scaled together.
    var zoom by remember(unit.path) { mutableFloatStateOf(1f) }
    var playing by remember { mutableStateOf(true) }
    var time by remember { mutableFloatStateOf(0f) }

    var scene by remember(unit.path) { mutableStateOf<UnitVisual?>(null) }
    var mapScene by remember(projectRoot) { mutableStateOf<MapScene?>(null) }
    var loadError by remember(unit.path) { mutableStateOf<String?>(null) }
    var loading by remember(unit.path) { mutableStateOf(true) }
    var terrainTextures by remember(projectRoot) { mutableStateOf<TerrainTextures?>(null) }
    var terrainMap by remember(projectRoot) { mutableStateOf<TerrainMap?>(null) }
    var builderTarget by remember(projectRoot) { mutableStateOf<UnitVisual?>(null) }

    val tintCache = remember { TeamTintCache() }
    val terrainKind = scene?.terrainKind ?: TerrainKind.GRASS

    LaunchedEffect(projectRoot) {
        // Load the map independently: it must not wait for the attack dummy,
        // which decodes its own ini and textures.
        mapScene = runCatching { UnitPreviewRepository.loadMap(projectRoot) }.getOrNull()
    }

    LaunchedEffect(projectRoot) {
        terrainTextures = runCatching { UnitPreviewRepository.loadTerrain(projectRoot) }.getOrNull()
        builderTarget = runCatching { UnitPreviewRepository.loadBuilderTarget() }.getOrNull()
    }

    LaunchedEffect(terrainTextures, terrainSeed, terrainKind, mapScene) {
        // The pre-rendered map is the primary background. Keep the procedural
        // grass/water path as a fallback for a kit without map assets.
        if (mapScene != null) return@LaunchedEffect
        val textures = terrainTextures ?: TerrainTextures(grass = null)
        if (terrainKind == TerrainKind.GRASS && textures.grass == null) return@LaunchedEffect
        terrainMap = withContext(Dispatchers.Default) {
            runCatching { buildTerrainMap(terrainSeed, textures, terrainKind) }.getOrNull()
        }
    }

    val renderFingerprint = remember(unit.path, unit.document) {
        UnitRenderFields.fingerprint(unit.document)
    }

    LaunchedEffect(unit.path, renderFingerprint) {
        delay(160)
        loading = true
        val result = runCatching { UnitPreviewRepository.load(projectRoot, unit) }
        result.onSuccess {
            scene = it
            loadError = null
        }.onFailure {
            loadError = it.message ?: it::class.simpleName ?: "unknown"
        }
        loading = false
    }

    LaunchedEffect(mode) {
        time = 0f
    }

    // A real map tile is 20 px; at 4x the viewport shows about six tiles.
    // Start slightly zoomed out so the shoreline that justifies the anchor is
    // visible behind land and water units.
    LaunchedEffect(mapScene) {
        if (mapScene != null) zoom = 0.75f
    }

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (last != 0L) {
                time = (time + ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)) % 1000f
            }
            last = now
        }
    }

    val currentScene = scene
    val canMove = currentScene?.capabilities?.movable ?: true
    val canAttack = currentScene?.capabilities?.canAttack ?: true

    LaunchedEffect(canMove, canAttack) {
        if (mode == PreviewMode.MOVE && !canMove) mode = PreviewMode.STATIC
        if (mode == PreviewMode.ATTACK && !canAttack) mode = PreviewMode.STATIC
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.PaneHeaderHeight)
                .padding(horizontal = Dimens.PanePadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.unit_preview),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            mapScene?.let { loadedMap ->
                Text(
                    text = loadedMap.mapName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (currentScene != null) {
                Text(
                    text = stringResource(
                        Res.string.preview_frames,
                        currentScene.totalFrames,
                        currentScene.frameWidth,
                        currentScene.frameHeight,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            }
        }
        HorizontalDivider()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .heightIn(min = 240.dp)
                .clipToBounds()
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (delta != 0f) {
                        val factor = if (delta < 0f) 1.12f else 1f / 1.12f
                        zoom = (zoom * factor).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                        event.changes.forEach { it.consume() }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read time inside the draw scope: the frame clock invalidates
                // the Canvas without recomposing the whole pane (toolbar,
                // header, chips) sixty times per second.
                val options = UnitRenderOptions(
                    mode = mode,
                    timeSeconds = time,
                    zoom = zoom,
                )
                val active = currentScene
                var pose = active?.let { UnitRenderer.computePose(it, options, size) }
                val activeMap = mapScene
                val anchor = activeMap?.anchor(active?.mapAnchorKind ?: MapAnchorKind.LAND)
                if (activeMap != null && anchor != null) {
                    drawMapScene(activeMap, size, anchor, options.zoom, options.unitScale)
                    // MapAnchor.view* is a camera centre. The unit still stands
                    // on the verified anchor, so offset its screen origin by the
                    // same camera shift (in map pixels) times the map scale.
                    if (pose != null) {
                        val mapScale = options.sceneScale()
                        val screenOffset = Offset(
                            (anchor.x - anchor.viewX) * mapScale,
                            (anchor.y - anchor.viewY) * mapScale,
                        )
                        pose = pose.copy(origin = pose.origin + screenOffset)
                    }
                } else {
                    val map = terrainMap
                    if (map != null) {
                        drawTerrain(map, size, options.zoom)
                    } else {
                        drawRect(Color(0xFF435F30))
                    }
                }
                if (active != null && pose != null) {
                    val target = builderTarget
                    if (mode == PreviewMode.ATTACK && target != null && pose.targetLocal != null) {
                        val targetAngle = (pose.targetAngle ?: 0f) + 180f
                        val targetPose = UnitPose(
                            origin = pose.origin + pose.targetLocal * options.sceneScale(),
                            bodyAngle = targetAngle,
                            turretAngles = target.turrets.map { targetAngle },
                            animation = null,
                            altitude = 0f,
                            recoil = target.turrets.map { 0f },
                            targetAngle = null,
                            targetLocal = null,
                            movePhase = 0f,
                        )
                        with(UnitRenderer) {
                            drawUnit(
                                visual = target,
                                options = options.copy(
                                    mode = PreviewMode.STATIC,
                                    teamIndex = 2,
                                    timeSeconds = 0f,
                                    bodyAngle = targetAngle,
                                    turretAngle = null,
                                    unitScale = options.unitScale * 0.8f,
                                ),
                                pose = targetPose,
                                viewport = size,
                                tintCache = tintCache,
                            )
                        }
                    }
                    with(UnitRenderer) {
                        drawUnit(active, options, pose, size, tintCache)
                    }
                }
            }
            if (currentScene == null && loading) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(Res.string.preview_loading), style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (currentScene == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (loadError?.contains("image", true) == true) {
                                stringResource(Res.string.preview_unrenderable)
                            } else {
                                stringResource(Res.string.preview_load_failed, loadError ?: "")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ModeChip(PreviewMode.STATIC, stringResource(Res.string.preview_mode_static), mode) { mode = it }
                    if (canMove) {
                        ModeChip(PreviewMode.MOVE, stringResource(Res.string.preview_mode_move), mode) { mode = it }
                    }
                    if (canAttack) {
                        ModeChip(PreviewMode.ATTACK, stringResource(Res.string.preview_mode_attack), mode) { mode = it }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { playing = !playing }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(
                                if (playing) Res.string.preview_pause else Res.string.preview_play,
                            ),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (mapScene == null) {
                        IconButton(
                            onClick = { terrainSeed += 1 },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(Res.string.preview_reroll),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { zoom = (zoom - 0.5f).coerceAtLeast(MIN_MAP_ZOOM) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Remove,
                            contentDescription = stringResource(Res.string.preview_zoom_out),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { zoom = (zoom + 0.5f).coerceAtMost(MAX_MAP_ZOOM) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = stringResource(Res.string.preview_zoom_in),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    value: PreviewMode,
    label: String,
    current: PreviewMode,
    onSelect: (PreviewMode) -> Unit,
) {
    FilterChip(
        selected = value == current,
        onClick = { onSelect(value) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
    )
}
