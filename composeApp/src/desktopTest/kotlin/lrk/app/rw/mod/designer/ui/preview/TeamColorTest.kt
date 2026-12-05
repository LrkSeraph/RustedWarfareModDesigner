package lrk.app.rw.mod.designer.ui.preview

import kotlin.test.Test
import kotlin.test.assertEquals

class TeamColorTest {
    @Test
    fun `pure green replaces only green pixels`() {
        val green = 0xFF00FF00.toInt()
        val red = 0xFFD02013.toInt()
        val output = tintPixels(intArrayOf(green, 0xFF808080.toInt()), red, TeamColorMode.PURE_GREEN)

        val tinted = output[0]
        assertEquals(0xFF, (tinted ushr 24) and 0xFF)
        assertEquals(0xD0, (tinted ushr 16) and 0xFF)
        assertEquals(0x20, (tinted ushr 8) and 0xFF)
        assertEquals(0x13, tinted and 0xFF)
        assertEquals(0xFF808080.toInt(), output[1], "grayscale must not be tinted")
    }

    @Test
    fun `disabled mode returns source`() {
        val source = intArrayOf(0xFF00FF00.toInt())
        assertEquals(source[0], tintPixels(source, 0xFFD02013.toInt(), TeamColorMode.DISABLED)[0])
    }
}
