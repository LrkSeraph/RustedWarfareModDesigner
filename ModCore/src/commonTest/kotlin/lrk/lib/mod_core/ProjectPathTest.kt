package lrk.lib.mod_core

import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.isUnitJsonPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectPathTest {
    @Test
    fun `normalizes separators and dot segments`() {
        assertEquals("units/a/tank.json", ProjectPath.parse("units\\a\\tank.json")?.value)
        assertEquals("b.json", ProjectPath.parse("a/../b.json")?.value)
        assertEquals("units/a/b.json", ProjectPath.parse("./units//a/./b.json")?.value)
        assertEquals("", ProjectPath.parse("")?.value)
    }

    @Test
    fun `rejects absolute drive and escaping paths`() {
        assertNull(ProjectPath.parse("/etc/passwd"))
        assertNull(ProjectPath.parse("C:/temp/a.json"))
        assertNull(ProjectPath.parse("../a.json"))
        assertNull(ProjectPath.parse("units/../../a.json"))
        assertNull(ProjectPath.parse("units/a:b.json"))
    }

    @Test
    fun `rejects names that Windows cannot store`() {
        assertNull(ProjectPath.parse("units/CON.json"))
        assertNull(ProjectPath.parse("units/aux.txt"))
        assertNull(ProjectPath.parse("units/com1"))
        assertNull(ProjectPath.parse("units/lpt9.png"))
        assertNull(ProjectPath.parse("units/tank."))
        assertNull(ProjectPath.parse("units/tank /body.png"))
        assertNull(ProjectPath.parse("units/tank. /body.png"))
        assertTrue(ProjectPath.parse("units/conifer.png") != null)
        assertTrue(ProjectPath.parse("units/COM10.png") != null)
    }

    @Test
    fun `exposes parent name extension and prefix checks`() {
        val path = ProjectPath.require("units/a/tank.json")
        assertEquals("tank.json", path.name)
        assertEquals("json", path.extension)
        assertEquals("units/a", path.parent?.value)
        assertTrue(path.startsWith(ProjectPath.require("units")))
        assertTrue(path.startsWith(ProjectPath.require("units/a")))
        assertFalse(path.startsWith(ProjectPath.require("units/b")))
        assertTrue(path.isUnitJsonPath())
        assertFalse(ProjectPath.require("units/a/readme.txt").isUnitJsonPath())
        assertFalse(ProjectPath.require("images/a.json").isUnitJsonPath())
    }

    @Test
    fun `child rejects separators and traversal`() {
        val parent = ProjectPath.require("units/a")
        assertEquals("units/a/tank.json", parent.child("tank.json")?.value)
        assertNull(parent.child("../tank.json"))
        assertNull(parent.child("b/tank.json"))
    }
}
