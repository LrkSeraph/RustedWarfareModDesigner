package lrk.lib.mod_core

import lrk.lib.mod_core.ModVersion
import lrk.lib.mod_core.model.IniEntry
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.wire.ModInfoCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ModInfoCodecTest {
    @Test
    fun `decodes known fields and preserves unknown keys`() {
        val text = """
            [mod]
            title: My Mod
            description: hello
            tags: a, b
            minVersion: v1.16
            customKey: customValue
            [music]
            sourceFolder: music
            whenUsingUnitsFromThisMod_playExclusively: true
            otherMusic: 1
            [future]
            foo: bar
        """.trimIndent()

        val info = ModInfoCodec.decode(text)
        assertEquals("My Mod", info.title)
        assertEquals(listOf("a", "b"), info.tags)
        assertEquals(ModVersion.V_1_16, info.minVersion)
        assertEquals("music", info.music?.sourceFolder)
        assertEquals(true, info.music?.playMusic)
        assertEquals(
            setOf(
                IniEntry("mod", "customKey", "customValue"),
                IniEntry("music", "otherMusic", "1"),
                IniEntry("future", "foo", "bar"),
            ),
            info.extras.toSet(),
        )

        val encoded = ModInfoCodec.encode(info)
        assertTrue(encoded.contains("customKey: customValue"))
        assertTrue(encoded.contains("otherMusic: 1"))
        assertTrue(encoded.contains("[future]"))
        assertTrue(encoded.contains("foo: bar"))
    }

    @Test
    fun `round trips known defaults without losing extras`() {
        val info = ModInfo(
            title = "T",
            description = "D",
            extras = listOf(IniEntry("mod", "x", "y")),
        )
        val decoded = ModInfoCodec.decode(ModInfoCodec.encode(info))
        assertEquals("T", decoded.title)
        assertEquals("D", decoded.description)
        assertEquals(listOf(IniEntry("mod", "x", "y")), decoded.extras)
    }

    @Test
    fun `rejects malformed property lines`() {
        assertFailsWith<ModInfoCodec.ModInfoParseException> {
            ModInfoCodec.decode("[mod]\nnot a property")
        }
        assertFailsWith<ModInfoCodec.ModInfoParseException> {
            ModInfoCodec.decode("title: outside")
        }
    }
}
