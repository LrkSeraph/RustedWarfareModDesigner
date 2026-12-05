package lrk.lib.mod_core.io

import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.isUnitJsonPath
import lrk.lib.mod_core.wire.ModInfoCodec
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.nio.file.Path

/**
 * Incremental project writer.
 *
 * Each call writes exactly one file (or performs one move/backup). The session
 * decides which files are dirty and calls these methods; there is no "write the
 * whole project" operation.
 */
class ProjectWriter(val root: Path) {
    fun ensureLayout() {
        ProjectStorage.ensureProjectLayout(root)
    }

    fun writeNewProject(info: ModInfo) {
        ensureLayout()
        writeModInfo(info)
    }

    fun writeUnit(path: ProjectPath, unit: ProjectEntry.Unit) {
        require(path.isUnitJsonPath()) { "not a unit path: ${path.value}" }
        ProjectStorage.writeText(
            root,
            path,
            UnitJsonCodec.encode(unit.id, unit.document),
        )
    }

    fun writeModInfo(info: ModInfo) {
        ProjectStorage.writeText(
            root,
            ProjectPath.require("mod-info.txt"),
            ModInfoCodec.encode(info),
        )
    }

    fun writeText(path: ProjectPath, content: String) {
        ProjectStorage.writeText(root, path, content)
    }

    fun move(from: ProjectPath, to: ProjectPath) {
        ProjectStorage.move(root, from, to)
    }

    fun createDirectory(path: ProjectPath) {
        ProjectStorage.createDirectory(root, path)
    }

    fun backup(path: ProjectPath): ProjectPath {
        return ProjectStorage.backup(root, path)
    }

    fun readText(path: ProjectPath): String = ProjectStorage.readText(root, path)

    fun readBytes(path: ProjectPath): ByteArray = ProjectStorage.readBytes(root, path)
}
