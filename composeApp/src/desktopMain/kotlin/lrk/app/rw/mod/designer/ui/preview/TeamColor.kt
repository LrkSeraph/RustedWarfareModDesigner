package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import org.jetbrains.skia.Image as SkiaImage

/** Team palette copied from the engine defaults (0 = untinted source art). */
object TeamPalette {
    val colors: IntArray = intArrayOf(
        0xFF00FF00.toInt(), // green
        0xFFD02013.toInt(), // red
        0xFF0463F3.toInt(), // blue
        0xFFFFFF40.toInt(), // yellow
        0xFF00FFFF.toInt(), // cyan
        0xFFD0F8F7.toInt(), // white
        0xFF000000.toInt(), // black
        0xFFFF00EA.toInt(), // pink
        0xFFFF7F18.toInt(), // orange
        0xFF9368C4.toInt(), // purple
    )

    val names: List<String> = listOf(
        "Green", "Red", "Blue", "Yellow", "Cyan",
        "White", "Black", "Pink", "Orange", "Purple",
    )

    fun color(index: Int): Int = colors[((index % colors.size) + colors.size) % colors.size]
}

enum class TeamColorMode {
    PURE_GREEN,
    HUE_SHIFT,
    HUE_ADD,
    DISABLED;

    companion object {
        fun parse(raw: String?): TeamColorMode {
            return when (raw?.trim()?.lowercase()) {
                "hueshift", "hue_shift" -> HUE_SHIFT
                "hueadd", "hue_add" -> HUE_ADD
                "disabled", "none", "off" -> DISABLED
                else -> PURE_GREEN
            }
        }
    }
}

/**
 * Per-pixel team-color conversion. Deliberately matches the engine's
 * `lightness + team * greenness` math instead of a generic HSV replacement.
 */
fun tintPixels(pixels: IntArray, teamColor: Int, mode: TeamColorMode): IntArray {
    if (mode == TeamColorMode.DISABLED) return pixels
    val tr = (teamColor ushr 16) and 0xFF
    val tg = (teamColor ushr 8) and 0xFF
    val tb = teamColor and 0xFF
    val out = IntArray(pixels.size)
    for (i in pixels.indices) {
        val argb = pixels[i]
        val a = argb ushr 24
        if (a == 0) {
            out[i] = argb
            continue
        }
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val rgb = when (mode) {
            TeamColorMode.PURE_GREEN -> {
                if (g > 0 && kotlin.math.abs(r - b) <= 10) {
                    val light = r
                    val greenness = g - light
                    pack(
                        light + tr * greenness / 255,
                        light + tg * greenness / 255,
                        light + tb * greenness / 255,
                    )
                } else {
                    makeRgb(r, g, b)
                }
            }

            TeamColorMode.HUE_SHIFT -> {
                val light = minOf(r, g, b)
                val hueness = maxOf(
                    kotlin.math.abs(r - g),
                    kotlin.math.abs(g - b),
                    kotlin.math.abs(b - r),
                )
                if (hueness > 15) {
                    pack(
                        light + tr * hueness / 255,
                        light + tg * hueness / 255,
                        light + tb * hueness / 255,
                    )
                } else {
                    makeRgb(r, g, b)
                }
            }

            TeamColorMode.HUE_ADD -> pack(
                r + tr * 0.15f,
                g + tg * 0.15f,
                b + tb * 0.15f,
            )

            TeamColorMode.DISABLED -> makeRgb(r, g, b)
        }
        out[i] = (a shl 24) or rgb
    }
    return out
}

private fun pack(r: Int, g: Int, b: Int): Int = makeRgb(r, g, b)

private fun pack(r: Float, g: Float, b: Float): Int = makeRgb(
    r.toInt().coerceIn(0, 255),
    g.toInt().coerceIn(0, 255),
    b.toInt().coerceIn(0, 255),
)

private fun makeRgb(r: Int, g: Int, b: Int): Int =
    (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

/** Lazily produces and caches team-tinted variants of a decoded texture. */
class TeamTintCache {
    private val cache = ConcurrentHashMap<TintKey, ImageBitmap>()

    fun tinted(texture: VisualTexture, teamIndex: Int, mode: TeamColorMode): ImageBitmap {
        if (mode == TeamColorMode.DISABLED || teamIndex == 0) return texture.bitmap
        val key = TintKey(texture.path, teamIndex, mode)
        return cache.getOrPut(key) { tintBitmap(texture.bitmap, TeamPalette.color(teamIndex), mode) }
    }

    private fun tintBitmap(bitmap: ImageBitmap, teamColor: Int, mode: TeamColorMode): ImageBitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return bitmap
        val pixels = IntArray(width * height)
        bitmap.readPixels(pixels, 0, 0, width, height)
        val tinted = tintPixels(pixels, teamColor, mode)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, width, height, tinted, 0, width)
        val encoded = ByteArrayOutputStream()
        ImageIO.write(image, "png", encoded)
        return SkiaImage.makeFromEncoded(encoded.toByteArray()).toComposeImageBitmap()
    }

    private data class TintKey(
        val path: String,
        val teamIndex: Int,
        val mode: TeamColorMode,
    )
}
