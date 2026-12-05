package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.model.ProjectPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectFileClassifierTest {
    @Test
    fun `classifies project files`() {
        assertEquals(ProjectFileKind.MOD_INFO, ProjectFileClassifier.classify(ProjectPath.require("mod-info.txt")))
        assertEquals(ProjectFileKind.MOD_INFO, ProjectFileClassifier.classify(ProjectPath.require("MOD-INFO.TXT")))
        assertEquals(ProjectFileKind.README, ProjectFileClassifier.classify(ProjectPath.require("README.md")))
        assertEquals(ProjectFileKind.TEXT, ProjectFileClassifier.classify(ProjectPath.require("units/README.md")))
        assertEquals(ProjectFileKind.UNIT_JSON, ProjectFileClassifier.classify(ProjectPath.require("units/tank/tank.json")))
        assertEquals(ProjectFileKind.UNIT_JSON, ProjectFileClassifier.classify(ProjectPath.require("units/a/b/TANK.JSON")))
        assertEquals(ProjectFileKind.TEXT, ProjectFileClassifier.classify(ProjectPath.require("notes.json")))
        assertEquals(ProjectFileKind.IMAGE, ProjectFileClassifier.classify(ProjectPath.require("images/a.PNG")))
        assertEquals(ProjectFileKind.AUDIO, ProjectFileClassifier.classify(ProjectPath.require("audio/a.OGG")))
        assertEquals(ProjectFileKind.TEXT, ProjectFileClassifier.classify(ProjectPath.require("all-units.template")))
        assertEquals(ProjectFileKind.BINARY, ProjectFileClassifier.classify(ProjectPath.require("data.bin")))
    }

    @Test
    fun `index and package rules exclude generated and backup files`() {
        assertTrue(ProjectFileClassifier.shouldIndex(ProjectPath.require("units/a.json")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require("build/out.txt")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require(".git/config")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require("desktop.ini")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require("images/Thumbs.db")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require(".DS_Store")))
        assertFalse(ProjectFileClassifier.shouldIndex(ProjectPath.require("notes.txt.removed")))
        assertFalse(ProjectFileClassifier.shouldPackage(ProjectPath.require("mod.rwmod")))
        assertFalse(ProjectFileClassifier.shouldPackage(ProjectPath.require("backup.zip")))
        assertTrue(ProjectFileClassifier.shouldPackage(ProjectPath.require("notes.txt")))
    }
}
