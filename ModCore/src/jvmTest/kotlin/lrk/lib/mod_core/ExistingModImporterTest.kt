package lrk.lib.mod_core

import lrk.lib.mod_core.importer.ExistingModImporter
import lrk.lib.mod_core.importer.ImportOptions
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ExistingModImporterTest {
    private fun source(): java.nio.file.Path {
        val source = Files.createTempDirectory("rwmd-source-")
        source.resolve("mod-info.txt").writeText("[mod]\ntitle: Source\n")
        source.resolve("units").createDirectories()
        source.resolve("units/tank.ini").writeText(
            """
                [core]
                name: tank
                [graphics]
                image: tank.png
                [comment_metadata]
                uuid: tank-uuid
            """.trimIndent(),
        )
        source.resolve("images").createDirectories()
        source.resolve("images/tank.png").writeBytes("PNG".toByteArray())
        source.resolve("README.md").writeText("readme")
        return source
    }

    @Test
    fun `imports a directory into the new json format`() {
        val source = source()
        val target = Files.createTempDirectory("rwmd-target-").resolve("mod")

        val result = ExistingModImporter.importMod(source, target)
        assertTrue(result.success, result.issues.joinToString("\n"))
        assertTrue(target.resolve("units/tank.json").exists())
        assertTrue(target.resolve("images/tank.png").exists())
        assertTrue(target.resolve("mod-info.txt").exists())
        assertTrue(target.resolve("README.md").exists())

        val decoded = assertIs<UnitDecodeResult.Success>(
            UnitJsonCodec.decode(target.resolve("units/tank.json").readText()),
        )
        assertEquals("tank-uuid", decoded.unit.id.value)
        assertEquals("tank", decoded.unit.document.firstValue("core", "name"))
        assertEquals("ROOT:images/tank.png", decoded.unit.document.firstValue("graphics", "image"))
    }

    @Test
    fun `import generates a uuid when metadata is absent`() {
        val source = source()
        source.resolve("units/tank.ini").writeText("[core]\nname: tank\n")
        val target = Files.createTempDirectory("rwmd-target-").resolve("mod")

        val result = ExistingModImporter.importMod(
            source,
            target,
            ImportOptions(uuidProvider = { "generated-uuid" }),
        )
        assertTrue(result.success, result.issues.joinToString("\n"))
        val decoded = assertIs<UnitDecodeResult.Success>(
            UnitJsonCodec.decode(target.resolve("units/tank.json").readText()),
        )
        assertEquals("generated-uuid", decoded.unit.id.value)
        assertTrue(result.units.single().uuidGenerated)
    }

    @Test
    fun `refuses a non-empty target`() {
        val source = source()
        val target = Files.createTempDirectory("rwmd-target-")
        target.resolve("existing").writeText("x")

        val result = ExistingModImporter.importMod(source, target)
        assertEquals(false, result.success)
        assertTrue(result.issues.any { it.code == "I002" })
    }
}
