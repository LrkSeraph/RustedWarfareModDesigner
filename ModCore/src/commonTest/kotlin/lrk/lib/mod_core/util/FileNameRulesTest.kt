package lrk.lib.mod_core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileNameRulesTest {
    @Test
    fun `rejects Windows device names with or without extension`() {
        listOf("CON", "con", "CON.json", "aux.txt", "NUL", "COM1.png", "lpt9").forEach {
            assertFalse(FileNameRules.isPortableSegment(it), it)
        }
        listOf("conifer.png", "console", "COM10.png", "LPT0.txt").forEach {
            assertTrue(FileNameRules.isPortableSegment(it), it)
        }
    }

    @Test
    fun `rejects trailing dots spaces and illegal characters`() {
        listOf("tank.", "tank ", "tank:1.json", "a/b", "a\\b", "a?b", "a*b").forEach {
            assertFalse(FileNameRules.isPortableSegment(it), it)
        }
        assertTrue(FileNameRules.isPortableSegment("tank.json"))
        assertTrue(FileNameRules.isPortableSegment("我的 坦克.json"))
    }

    @Test
    fun `sanitizes imported names into portable ones`() {
        assertEquals("_CON", FileNameRules.sanitizeSegment("CON", "unit"))
        assertEquals("_con.txt", FileNameRules.sanitizeSegment("con.txt", "unit"))
        assertEquals("tank", FileNameRules.sanitizeSegment("tank. ", "unit"))
        assertEquals("_aux.png", FileNameRules.sanitizeFileName("aux.png"))
        assertEquals("conifer.png", FileNameRules.sanitizeFileName("conifer.png"))
    }
}
