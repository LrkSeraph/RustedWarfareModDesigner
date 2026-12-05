package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.ProjectBuilder
import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectIssueSeverity
import lrk.lib.mod_core.model.ProjectPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectTreeBuilderTest {
    @Test
    fun `tree derives order kind and nested directories from the project`() {
        val builder = ProjectBuilder()
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u1")
        builder.addUnit(ProjectPath.require("units/a/tank.json"), unit.id, unit.document)
        builder.addFile(ProjectPath.require("mod-info.txt"))
        builder.addFile(ProjectPath.require("README.md"))
        builder.addFile(ProjectPath.require("images/body.png"))
        builder.addFile(ProjectPath.require("notes.txt"))
        builder.addEmptyDirectory(ProjectPath.require("empty"))
        val tree = ProjectTreeBuilder.build(builder.build().project)

        assertEquals(listOf("units", "empty", "images", "mod-info.txt", "README.md", "notes.txt"), tree.map { it.name })
        assertEquals("units", tree[0].name)
        assertTrue(tree[0].isDirectory)
        assertEquals("a", tree[0].children.single().name)
        assertEquals("tank.json", tree[0].children.single().children.single().name)
        assertFalse(tree[0].children.single().children.single().unloaded)
        assertEquals(ProjectFileKind.UNIT_JSON, tree[0].children.single().children.single().kind)
        assertEquals(ProjectFileKind.IMAGE, tree[2].children.single().kind)
    }

    @Test
    fun `unloaded units remain visible`() {
        val builder = ProjectBuilder()
        val issue = ProjectIssue("P005", ProjectIssueSeverity.ERROR, "units/bad.json", "bad")
        builder.addUnloadedUnit(ProjectPath.require("units/bad.json"), issue)
        val tree = ProjectTreeBuilder.build(builder.build().project)
        val node = tree.single().children.single()
        assertTrue(node.unloaded)
        assertEquals(ProjectFileKind.UNIT_JSON, node.kind)
    }
}
