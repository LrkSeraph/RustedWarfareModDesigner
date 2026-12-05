package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

data class TerrainTextures(
    val grass: VisualTexture?,
    val water: VisualTexture? = null,
)

/**
 * A pre-rendered grass field.
 *
 * The preview camera never leaves this map: zooming only changes which centred
 * crop is shown, so the terrain does not need to be re-tiled every frame and
 * the unit sprite can stay at a fixed pixel scale on top of it.
 */
enum class TerrainKind {
    GRASS,
    WATER,
}

data class TerrainMap(
    val image: ImageBitmap,
    val worldSize: Int,
    val kind: TerrainKind,
)

private const val TERRAIN_WORLD_SIZE = 2048
private const val TERRAIN_CELL_SIZE = 32
private const val WATER_TILE = 20

private val GRASS_PATCHES = arrayOf(
    intArrayOf(0, 0, 20, 20),
    intArrayOf(20, 0, 20, 20),
    intArrayOf(40, 0, 20, 20),
    intArrayOf(60, 0, 20, 20),
)

/**
 * Builds the whole map once. The caller owns the resulting bitmap and reuses
 * it until the seed or the grass atlas changes.
 */
fun buildTerrainMap(
    seed: Int,
    textures: TerrainTextures,
    kind: TerrainKind = TerrainKind.GRASS,
    worldSize: Int = TERRAIN_WORLD_SIZE,
    cellSize: Int = TERRAIN_CELL_SIZE,
): TerrainMap {
    val image = ImageBitmap(worldSize, worldSize)
    val mapSize = Size(worldSize.toFloat(), worldSize.toFloat())
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(image),
        size = mapSize,
    ) {
        when (kind) {
            TerrainKind.GRASS -> drawGrassMap(seed, textures, worldSize, cellSize)
            TerrainKind.WATER -> drawWaterMap(seed, worldSize, cellSize, textures.water)
        }
    }
    return TerrainMap(image = image, worldSize = worldSize, kind = kind)
}

private fun DrawScope.drawGrassMap(
    seed: Int,
    textures: TerrainTextures,
    worldSize: Int,
    cellSize: Int,
) {
    drawRect(Color(0xFF3F5A2D))
    textures.grass?.let { atlas ->
        tilePatches(
            texture = atlas,
            patches = GRASS_PATCHES,
            cellSize = cellSize.toFloat(),
            worldSize = worldSize,
            alpha = 0.96f,
        )
    }

    // Large, very soft light patches break up the tiling without
    // introducing a recognizable landscape feature.
    val random = Random(seed)
    repeat(12) {
        val cx = random.nextFloat() * worldSize
        val cy = random.nextFloat() * worldSize
        val radius = worldSize * (0.06f + random.nextFloat() * 0.05f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x1A8FB86A), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius,
            ),
            radius = radius,
            center = Offset(cx, cy),
        )
    }

    val tuftDark = Color(0x55243C18)
    val tuftLight = Color(0x558FB466)
    repeat((worldSize * worldSize / 900)) {
        val x = random.nextFloat() * worldSize
        val y = random.nextFloat() * worldSize
        val h = 3f + random.nextFloat() * 5f
        drawLine(tuftLight, Offset(x, y), Offset(x - 2f, y - h), strokeWidth = 1f)
        drawLine(tuftDark, Offset(x + 1f, y), Offset(x + 3f, y - h * 0.8f), strokeWidth = 1f)
    }
}

private fun DrawScope.drawWaterMap(
    seed: Int,
    worldSize: Int,
    cellSize: Int,
    atlas: VisualTexture?,
) {
    drawRect(Color(0xFF2F86C4))
    if (atlas == null || atlas.width < WATER_TILE || atlas.height < WATER_TILE) return

    val cell = cellSize.toInt().coerceAtLeast(1)
    val columns = ceil(worldSize / cell.toFloat()).toInt()
    val variantsX = (atlas.width / WATER_TILE).coerceAtLeast(1)
    val variantsY = (atlas.height / WATER_TILE).coerceAtLeast(1)
    val variants = variantsX * variantsY
    for (row in 0 until columns) {
        for (col in 0 until columns) {
            val variant = Math.floorMod(col * 13 + row * 7 + seed, variants)
            val patch = intArrayOf(
                (variant % variantsX) * WATER_TILE,
                (variant / variantsX) * WATER_TILE,
                WATER_TILE,
                WATER_TILE,
            )
            drawAtlasPatch(
                texture = atlas,
                patch = patch,
                dstTopLeft = Offset((col * cell).toFloat(), (row * cell).toFloat()),
                dstSize = Size(cell.toFloat(), cell.toFloat()),
                alpha = 1f,
            )
        }
    }
    // The game's shallow-water tile is a little dark; this keeps its texture
    // but lifts it towards the light-blue preview palette.
    drawRect(Color(0x73BCE9F7), blendMode = BlendMode.Screen)
}

/**
 * Draws the centred crop of [map]. [zoom] only affects the terrain; units are
 * drawn by [UnitRenderer] at their own fixed scale.
 */
fun DrawScope.drawTerrain(
    map: TerrainMap,
    size: Size,
    zoom: Float,
) {
    val scale = zoom.coerceIn(0.25f, 8f)
    val srcWidth = minOf(map.worldSize.toFloat(), size.width / scale)
    val srcHeight = minOf(map.worldSize.toFloat(), size.height / scale)
    val srcX = (map.worldSize - srcWidth) / 2f
    val srcY = (map.worldSize - srcHeight) / 2f
    drawRect(Color(0xFF3F5A2D))
    drawImage(
        image = map.image,
        srcOffset = IntOffset(srcX.roundToInt(), srcY.roundToInt()),
        srcSize = IntSize(srcWidth.roundToInt().coerceAtLeast(1), srcHeight.roundToInt().coerceAtLeast(1)),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.None,
    )
    drawVignette(size)
}

private fun DrawScope.tilePatches(
    texture: VisualTexture,
    patches: Array<IntArray>,
    cellSize: Float,
    worldSize: Int,
    alpha: Float,
) {
    val cell = cellSize.toInt().coerceAtLeast(1)
    val columns = ceil(worldSize / cell.toFloat()).toInt()
    for (row in 0 until columns) {
        for (col in 0 until columns) {
            val patch = patches[Math.floorMod(col * 31 + row * 17, patches.size)]
            drawAtlasPatch(
                texture = texture,
                patch = patch,
                dstTopLeft = Offset((col * cell).toFloat(), (row * cell).toFloat()),
                dstSize = Size(cell.toFloat(), cell.toFloat()),
                alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawAtlasPatch(
    texture: VisualTexture,
    patch: IntArray,
    dstTopLeft: Offset,
    dstSize: Size,
    alpha: Float,
) {
    val x = patch[0].coerceIn(0, max(0, texture.width - 1))
    val y = patch[1].coerceIn(0, max(0, texture.height - 1))
    val w = patch[2].coerceAtMost(texture.width - x).coerceAtLeast(1)
    val h = patch[3].coerceAtMost(texture.height - y).coerceAtLeast(1)
    drawImage(
        image = texture.bitmap,
        srcOffset = IntOffset(x, y),
        srcSize = IntSize(w, h),
        dstOffset = IntOffset(dstTopLeft.x.roundToInt(), dstTopLeft.y.roundToInt()),
        dstSize = IntSize(
            dstSize.width.roundToInt().coerceAtLeast(1),
            dstSize.height.roundToInt().coerceAtLeast(1),
        ),
        alpha = alpha,
        filterQuality = FilterQuality.None,
    )
}

internal fun DrawScope.drawVignette(size: Size) {
    val radius = max(size.width, size.height) * 0.72f
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0x55000000)),
            center = Offset(size.width / 2f, size.height / 2f),
            radius = radius,
        ),
    )
}
