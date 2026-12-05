package lrk.lib.mod_core

import lrk.lib.mod_core.edit.ProjectCommand
import lrk.lib.mod_core.edit.ProjectEditor
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectBuilder
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectEditorTest {
    private fun project(): ModProject {
        val builder = ProjectBuilder()
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u1")
        builder.addUnit(ProjectPath.require("units/a/tank.json"), unit.id, unit.document)
        builder.addFile(ProjectPath.require("notes.txt"))
        builder.addEmptyDirectory(ProjectPath.require("empty"))
        return builder.build().project
    }

    @Test
    fun `builder rejects duplicate paths and ids`() {
        val builder = ProjectBuilder()
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u1")
        assertTrue(builder.addUnit(ProjectPath.require("units/a.json"), unit.id, unit.document))
        assertFalse(builder.addUnit(ProjectPath.require("units/A.json"), UnitId("u2"), unit.document))
        assertFalse(builder.addUnit(ProjectPath.require("units/b.json"), unit.id, unit.document))
        assertTrue(builder.addFile(ProjectPath.require("assets/c.txt")))
        assertFalse(builder.addFile(ProjectPath.require("assets/C.txt")))
        val result = builder.build()
        assertTrue(result.issues.any { it.code == "P006" })
        assertTrue(result.issues.any { it.code == "P007" })
    }

    @Test
    fun `renaming a unit keeps its identity and document`() {
        val project = project()
        val target = ProjectPath.require("units/b/renamed.json")
        val result = ProjectEditor.apply(
            project,
            ProjectCommand.RenamePath(ProjectPath.require("units/a/tank.json"), target),
        )
        assertTrue(result.changed)
        assertNull(result.issue)
        assertNotNull(project.entry(ProjectPath.require("units/a/tank.json")))
        assertIs<ProjectEntry.Unit>(result.project.entry(target))
        assertEquals(target, result.project.unitById[UnitId("u1")]?.path)
        assertEquals("u1", result.project.unitById[UnitId("u1")]?.id?.value)
    }

    @Test
    fun `renaming a directory keeps child units`() {
        val result = ProjectEditor.apply(
            project(),
            ProjectCommand.RenamePath(ProjectPath.require("units/a"), ProjectPath.require("units/z")),
        )
        assertTrue(result.changed)
        assertNotNull(result.project.unit(ProjectPath.require("units/z/tank.json")))
    }

    @Test
    fun `rename refuses to move a unit outside units`() {
        val result = ProjectEditor.apply(
            project(),
            ProjectCommand.RenamePath(
                ProjectPath.require("units/a/tank.json"),
                ProjectPath.require("other/tank.json"),
            ),
        )
        assertFalse(result.changed)
        assertEquals("P013", result.issue?.code)
    }

    @Test
    fun `rename refuses to turn a text file into a unit`() {
        val result = ProjectEditor.apply(
            project(),
            ProjectCommand.RenamePath(
                ProjectPath.require("notes.txt"),
                ProjectPath.require("units/notes.json"),
            ),
        )
        assertFalse(result.changed)
        assertEquals("P013", result.issue?.code)
    }

    @Test
    fun `removing a directory removes its units and empty children`() {
        val result = ProjectEditor.apply(
            project(),
            ProjectCommand.RemovePath(ProjectPath.require("units/a")),
        )
        assertTrue(result.changed)
        assertTrue(result.project.entries.isEmpty() || result.project.entries.keys.none { it.value.startsWith("units/a/") })
    }

    @Test
    fun `replace unit document changes content but not path`() {
        val project = project()
        val path = ProjectPath.require("units/a/tank.json")
        val newDocument = UnitDocument.EMPTY
        val result = ProjectEditor.apply(
            project,
            ProjectCommand.ReplaceUnitDocument(UnitId("u1"), newDocument),
        )
        assertTrue(result.changed)
        assertEquals(newDocument, result.project.unit(path)?.document)
        assertEquals("u1", result.project.unitById[UnitId("u1")]?.id?.value)
    }

    @Test
    fun `adding a unit with a used id fails`() {
        val unit = UnitJsonFactory.minimal("other", "1", "1", "1", "1", uuid = "u1")
        val result = ProjectEditor.apply(
            project(),
            ProjectCommand.AddUnit(
                ProjectPath.require("units/other.json"),
                unit.id,
                unit.document,
            ),
        )
        assertFalse(result.changed)
        assertEquals("P007", result.issue?.code)
    }
}
