package lrk.app.rw.mod.designer

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Keeps the English and Chinese resource sets honest.
 *
 * Compose resources silently falls back to the base locale, so a missing
 * translation only shows up in the UI. This test fails at build time instead.
 */
class I18nResourcesTest {
    @Test
    fun englishAndChineseDefineTheSameKeys() {
        val english = readResources("values")
        val chinese = readResources("values-zh")

        assertEquals(english.keys, chinese.keys, "locale key sets differ")
        assertTrue(english.keys.isNotEmpty())
    }

    @Test
    fun everyValueIsNonBlankAndKeepsFormatArguments() {
        val english = readResources("values")
        val chinese = readResources("values-zh")

        english.forEach { (key, value) ->
            assertTrue(value.isNotBlank(), "empty English value for $key")
            assertEquals(formatArgs(value).toSet(), formatArgs(chinese.getValue(key)).toSet(), "format args differ for $key")
        }
        chinese.forEach { (key, value) ->
            assertTrue(value.isNotBlank(), "empty Chinese value for $key")
        }
    }

    @Test
    fun productAndDomainNamesStayUnchanged() {
        val english = readResources("values")
        val chinese = readResources("values-zh")

        assertEquals("RustedWarfareModDesigner", english.getValue("app_name"))
        assertEquals("RustedWarfareModDesigner", chinese.getValue("app_name"))
        assertTrue(chinese.getValue("sections").contains("section"))
        assertTrue(chinese.getValue("add_section").contains("section"))
        assertTrue(chinese.getValue("section_kind").contains("section"))
    }

    private fun readResources(directory: String): Map<String, String> {
        val root = locateResources(directory)
        val result = linkedMapOf<String, String>()
        Files.list(root).use { files ->
            files.filter { it.fileName.toString().endsWith(".xml") }
                .sorted()
                .forEach { file ->
                    val text = Files.readString(file)
                    STRING.findAll(text).forEach { match ->
                        val key = match.groupValues[1]
                        val value = match.groupValues[2]
                        assertTrue(result.put(key, value) == null, "duplicate key $key")
                    }
                }
        }
        return result
    }

    private fun locateResources(directory: String): Path {
        val candidates = listOf(
            Path.of("src/commonMain/composeResources/$directory"),
            Path.of("composeApp/src/commonMain/composeResources/$directory"),
            Path.of("RustedWarfareModDesigner/composeApp/src/commonMain/composeResources/$directory"),
        )
        return candidates.firstOrNull { Files.isDirectory(it) }
            ?: error("cannot locate composeResources/$directory from ${Path.of("").toAbsolutePath()}")
    }

    private fun formatArgs(value: String): List<String> {
        return FORMAT_ARG.findAll(value).map { it.groupValues[1] }.sorted().toList()
    }

    private companion object {
        val STRING = Regex(
            """<(?:string|plurals) name="([^"]+)">(.*?)</(?:string|plurals)>""",
            setOf(RegexOption.DOT_MATCHES_ALL),
        )
        val FORMAT_ARG = Regex("""%(\d+)\$[sd]""")
    }
}
