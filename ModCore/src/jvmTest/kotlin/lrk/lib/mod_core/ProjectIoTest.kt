package lrk.lib.mod_core

import lrk.lib.mod_core.archive.normalizeArchivePath
import lrk.lib.mod_core.io.ProjectExporter
import lrk.lib.mod_core.io.ProjectLoader
import lrk.lib.mod_core.io.ProjectPersistenceException
import lrk.lib.mod_core.io.ProjectStorage
import lrk.lib.mod_core.io.ProjectWriter
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ProjectIoTest {
    private fun projectRoot(): java.nio.file.Path {
        val root = Files.createTempDirectory("rwmd-project-")
        root.resolve("mod-info.txt").writeText("[mod]\ntitle: Test\n")
        root.resolve("images").createDirectories().resolve("body.png").writeBytes("PNG".toByteArray())
        root.resolve("notes.txt").writeText("notes")
        root.resolve("empty").createDirectories()
        return root
    }

    private fun writeUnit(root: java.nio.file.Path, relative: String, unit: lrk.lib.mod_core.wire.DecodedUnit) {
        val target = root.resolve(relative)
        target.parent.createDirectories()
        target.writeText(UnitJsonCodec.encode(unit.id, unit.document))
    }

    @Test
    fun `archive paths reject Windows-unsafe entries`() {
        assertNull(normalizeArchivePath("units/CON.json"))
        assertNull(normalizeArchivePath("units/tank."))
        assertNull(normalizeArchivePath("units/tank /body.png"))
        assertEquals("units/tank/body.png", normalizeArchivePath("units\\tank\\body.png"))
    }

    @Test
    fun `loads units resources and empty directories`() {
        val root = projectRoot()
        val unit = UnitJsonFactory.minimal("tank", "10", "5", "100", "200", uuid = "u1")
        writeUnit(root, "units/a/tank.json", unit)

        val loaded = ProjectLoader().load(root)
        assertTrue(loaded.success, loaded.issues.joinToString("\n"))
        assertEquals(1, loaded.project.units.size)
        assertEquals("u1", loaded.project.units.single().id.value)
        assertEquals(ProjectPath.require("units/a/tank.json"), loaded.project.units.single().path)
        assertTrue(loaded.project.files.contains(ProjectPath.require("images/body.png")))
        assertTrue(loaded.project.files.contains(ProjectPath.require("notes.txt")))
        assertTrue(loaded.project.emptyDirectories.contains(ProjectPath.require("empty")))
    }

    @Test
    fun `broken unit stays visible as unloaded`() {
        val root = projectRoot()
        writeUnit(root, "units/good.json", UnitJsonFactory.minimal("good", "1", "1", "1", "1", uuid = "good"))
        root.resolve("units/broken.json").writeText("{ not json")

        val loaded = ProjectLoader().load(root)
        assertFalse(loaded.success)
        assertEquals(listOf("good"), loaded.project.units.map { it.id.value })
        assertEquals(1, loaded.project.unloadedUnits.size)
        assertTrue(loaded.project.unloadedUnits.single().second.issue.code == "P005")
        assertTrue(loaded.issues.any { it.code == "P005" })
    }

    @Test
    fun `duplicate uuid marks the later file unloaded`() {
        val root = projectRoot()
        writeUnit(root, "units/a.json", UnitJsonFactory.minimal("a", "1", "1", "1", "1", uuid = "same"))
        writeUnit(root, "units/b.json", UnitJsonFactory.minimal("b", "1", "1", "1", "1", uuid = "same"))

        val loaded = ProjectLoader().load(root)
        assertEquals(1, loaded.project.units.size)
        assertEquals(1, loaded.project.unloadedUnits.size)
        assertTrue(loaded.issues.any { it.code == "P007" })
    }

    @Test
    fun `writer writes a single unit and backup keeps the file`() {
        val root = projectRoot()
        val writer = ProjectWriter(root)
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u1")
        val path = ProjectPath.require("units/a/tank.json")
        writer.writeUnit(path, ProjectEntry.Unit(unit.id, unit.document))

        val loaded = ProjectLoader().load(root)
        assertEquals(1, loaded.project.units.size)

        val backup = writer.backup(path)
        assertEquals("units/a/tank.json.removed", backup.value)
        assertTrue(root.resolve(backup.value).exists())
        assertFalse(root.resolve(path.value).exists())
    }

    @Test
    fun `case-only rename works on case-insensitive filesystems`() {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            return
        }
        val root = projectRoot()
        val from = ProjectPath.require("units/Foo.json")
        val to = ProjectPath.require("units/foo.json")
        val file = root.resolve(from.value)
        file.parent.createDirectories()
        file.writeText("{}")

        ProjectStorage.move(root, from, to)

        val listed = Files.list(root.resolve("units")).use { stream ->
            stream.map { it.fileName.toString() }.toList()
        }
        assertEquals(listOf("foo.json"), listed)
    }

    @Test
    fun `export writes ini units and resource files but no json`() {
        val root = projectRoot()
        val unit = UnitJsonFactory.minimal("tank", "10", "5", "100", "200", uuid = "u1")
        writeUnit(root, "units/a/tank.json", unit)
        root.resolve("README.md").writeText("readme")

        val loaded = ProjectLoader().load(root)
        val target = root.parent.resolve("out.rwmod")
        ProjectExporter(root).export(loaded.project, target)

        ZipFile(target.toFile()).use { zip ->
            assertNotNull(zip.getEntry("units/a/tank.ini"))
            assertNotNull(zip.getEntry("README.md"))
            assertNotNull(zip.getEntry("images/body.png"))
            assertNotNull(zip.getEntry("notes.txt"))
            assertNotNull(zip.getEntry("mod-info.txt"))
            assertEquals(null, zip.getEntry("units/a/tank.json"))
            val ini = zip.getInputStream(zip.getEntry("units/a/tank.ini")).readBytes().decodeToString()
            assertTrue(ini.contains("name: tank"))
            assertTrue(ini.contains("[comment_metadata]"))
        }
    }

    @Test
    fun `export refuses an unloaded unit`() {
        val root = projectRoot()
        root.resolve("units").createDirectories()
        root.resolve("units/broken.json").writeText("{ not json")
        val loaded = ProjectLoader().load(root)
        try {
            ProjectExporter(root).export(loaded.project, root.parent.resolve("bad.rwmod"))
            fail("export should fail for an unloaded unit")
        } catch (e: ProjectPersistenceException) {
            assertTrue(e.message!!.contains("not loaded"))
        }
    }
}
