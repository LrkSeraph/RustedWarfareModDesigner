package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Where on the real map a unit can be shown.
 *
 * The map metadata is produced offline by `tools/render_map.py`, which also
 * verifies the terrain around every anchor. The runtime only needs to pick the
 * kind that matches the unit's movement mode.
 */
enum class MapAnchorKind {
    LAND,
    AIR,
    WATER,
    UNDERWATER,
}

@Serializable
data class MapCrop(
    val x: Int = 0,
    val y: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class MapAnchorData(
    val x: Float = 0f,
    val y: Float = 0f,
    val tileX: Int = 0,
    val tileY: Int = 0,
    val clearance: Int = 0,
    /** Optional camera centre; defaults to the unit anchor. */
    val cameraX: Float? = null,
    val cameraY: Float? = null,
)

@Serializable
data class MapManifest(
    val schema: Int = 1,
    val map: String = "",
    val source: String = "",
    val tileSize: Int = 20,
    val mapWidth: Int = 0,
    val mapHeight: Int = 0,
    val crop: MapCrop = MapCrop(),
    val anchors: Map<String, MapAnchorData> = emptyMap(),
)

/** Pre-rendered map crop plus the verified unit anchors inside it. */
data class MapScene(
    val mapName: String,
    val source: String,
    val image: VisualTexture,
    val tileSize: Int,
    val mapWidth: Int,
    val mapHeight: Int,
    val crop: MapCrop,
    val anchors: Map<MapAnchorKind, MapAnchor>,
) {
    /**
     * Best anchor for [kind]. Submarines fall back to water, aircraft to land;
     * a map that only proves one surface still renders every unit.
     */
    fun anchor(kind: MapAnchorKind): MapAnchor? {
        anchors[kind]?.let { return it }
        val fallback = when (kind) {
            MapAnchorKind.UNDERWATER -> MapAnchorKind.WATER
            MapAnchorKind.AIR -> MapAnchorKind.LAND
            MapAnchorKind.WATER -> MapAnchorKind.LAND
            MapAnchorKind.LAND -> MapAnchorKind.WATER
        }
        return anchors[fallback] ?: anchors.values.firstOrNull()
    }
}

data class MapAnchor(
    val x: Float,
    val y: Float,
    /** Camera centre may be shifted toward the shore while the unit stays put. */
    val cameraX: Float? = null,
    val cameraY: Float? = null,
) {
    val viewX: Float get() = cameraX ?: x
    val viewY: Float get() = cameraY ?: y
}

/**
 * Draws a centred crop of the pre-rendered map.
 *
 * The map is stored at one pixel per source pixel (20 px tiles). [unitScale] is
 * applied to the terrain as well as the unit, so a tank stays about 2.4 tiles
 * wide instead of looking four times too large. [zoom] is an extra inspection
 * zoom on top of that. This mirrors the old procedural terrain path, which drew
 * its 32 px cells at screen scale.
 */
fun DrawScope.drawMapScene(
    scene: MapScene,
    size: Size,
    anchor: MapAnchor,
    zoom: Float,
    unitScale: Float,
) {
    if (scene.image.width <= 0 || scene.image.height <= 0) return
    val scale = (unitScale * zoom.coerceIn(0.25f, 8f)).coerceIn(0.5f, 32f)
    val srcWidth = (size.width / scale).coerceAtMost(scene.image.width.toFloat()).coerceAtLeast(1f)
    val srcHeight = (size.height / scale).coerceAtMost(scene.image.height.toFloat()).coerceAtLeast(1f)
    val srcX = (anchor.viewX - srcWidth / 2f)
        .coerceIn(0f, (scene.image.width - srcWidth).coerceAtLeast(0f))
    val srcY = (anchor.viewY - srcHeight / 2f)
        .coerceIn(0f, (scene.image.height - srcHeight).coerceAtLeast(0f))
    drawImage(
        image = scene.image.bitmap,
        srcOffset = IntOffset(srcX.roundToInt(), srcY.roundToInt()),
        srcSize = IntSize(
            srcWidth.roundToInt().coerceAtLeast(1),
            srcHeight.roundToInt().coerceAtLeast(1),
        ),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.None,
    )
    drawVignette(size)
}
