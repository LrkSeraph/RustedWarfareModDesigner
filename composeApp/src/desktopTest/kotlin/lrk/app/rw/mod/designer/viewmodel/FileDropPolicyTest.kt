package lrk.app.rw.mod.designer.viewmodel

import lrk.app.rw.mod.designer.model.FileNode
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileDropPolicyTest {
    @Test
    fun `classifies ini image and audio case-insensitively`() {
        assertEquals(DroppedFileKind.UNIT_INI, FileDropPolicy.kindOf(Path.of("tank.INI")))
        assertEquals(DroppedFileKind.IMAGE, FileDropPolicy.kindOf(Path.of("body.PNG")))
        assertEquals(DroppedFileKind.AUDIO, FileDropPolicy.kindOf(Path.of("theme.Ogg")))
        assertNull(FileDropPolicy.kindOf(Path.of("notes.txt")))
        assertNull(FileDropPolicy.kindOf(Path.of("archive.rwmod")))
    }

    @Test
    fun `ini destinations stay below units`() {
        val units = ProjectPath.require("units")
        val subdirectory = ProjectPath.require("units/tanks")

        assertEquals(units, FileDropPolicy.destinationFor(DroppedFileKind.UNIT_INI, null))
        assertEquals(units, FileDropPolicy.destinationFor(DroppedFileKind.UNIT_INI, ProjectPath.ROOT))
        assertEquals(units, FileDropPolicy.destinationFor(DroppedFileKind.UNIT_INI, units))
        assertEquals(
            subdirectory,
            FileDropPolicy.destinationFor(DroppedFileKind.UNIT_INI, subdirectory),
        )
        assertNull(
            FileDropPolicy.destinationFor(
                DroppedFileKind.UNIT_INI,
                ProjectPath.require("images"),
            ),
        )
    }

    @Test
    fun `images and audio keep the hovered directory`() {
        val target = ProjectPath.require("units/tanks")

        assertEquals(
            ProjectPath.require("images"),
            FileDropPolicy.destinationFor(DroppedFileKind.IMAGE, null),
        )
        assertEquals(
            ProjectPath.require("audio"),
            FileDropPolicy.destinationFor(DroppedFileKind.AUDIO, ProjectPath.ROOT),
        )
        assertEquals(target, FileDropPolicy.destinationFor(DroppedFileKind.IMAGE, target))
        assertEquals(target, FileDropPolicy.destinationFor(DroppedFileKind.AUDIO, target))
    }

    @Test
    fun `accepts only when a file has a valid destination`() {
        val units = ProjectPath.require("units")
        val images = ProjectPath.require("images")
        val ini = Path.of("tank.ini")
        val image = Path.of("body.png")
        val text = Path.of("notes.txt")

        assertTrue(FileDropPolicy.accepts(listOf(ini), null))
        assertTrue(FileDropPolicy.accepts(listOf(ini), units))
        assertTrue(FileDropPolicy.accepts(listOf(image), images))
        assertTrue(FileDropPolicy.accepts(listOf(text, image), images))
        assertFalse(FileDropPolicy.accepts(listOf(ini), images))
        assertFalse(FileDropPolicy.accepts(listOf(text), null))
        assertFalse(FileDropPolicy.accepts(emptyList(), null))
    }

    @Test
    fun `row directory is the row itself or a file parent`() {
        val directory = FileNode(
            name = "tanks",
            path = ProjectPath.require("units/tanks"),
            isDirectory = true,
        )
        val file = FileNode(
            name = "tank.json",
            path = ProjectPath.require("units/tanks/tank.json"),
            isDirectory = false,
        )
        val rootFile = FileNode(
            name = "mod-info.txt",
            path = ProjectPath.require("mod-info.txt"),
            isDirectory = false,
        )

        assertEquals(ProjectPath.require("units/tanks"), FileDropPolicy.directoryFor(directory))
        assertEquals(ProjectPath.require("units/tanks"), FileDropPolicy.directoryFor(file))
        assertEquals(ProjectPath.ROOT, FileDropPolicy.directoryFor(rootFile))
    }
}
