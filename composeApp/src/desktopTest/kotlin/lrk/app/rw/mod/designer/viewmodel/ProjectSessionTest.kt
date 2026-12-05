package lrk.app.rw.mod.designer.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import lrk.app.rw.mod.designer.data.ProjectRepository
import lrk.app.rw.mod.designer.data.ProjectValidation
import lrk.app.rw.mod.designer.model.DocumentKey
import lrk.app.rw.mod.designer.model.NewProjectRequest
import lrk.lib.mod_core.edit.UnitDocumentEditor
import lrk.lib.mod_core.importer.ExistingModImportResult
import lrk.lib.mod_core.io.LoadedProject
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectBuilder
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectSessionTest {
    private fun fixture(): Triple<ProjectSession, FakeRepository, lrk.lib.mod_core.wire.DecodedUnit> {
        val root = Files.createTempDirectory("rwmd-session-")
        val unit = UnitJsonFactory.minimal("tank", "1", "1", "1", "1", uuid = "u1")
        val builder = ProjectBuilder()
        builder.addUnit(ProjectPath.require("units/a/tank.json"), unit.id, unit.document)
        builder.addFile(ProjectPath.require("mod-info.txt"))
        builder.addFile(ProjectPath.require("notes.txt"))
        val project = builder.build().project
        val repository = FakeRepository(LoadedProject(root, project, emptyList()))
        val session = ProjectSession(
            repository = repository,
            recentProjects = null,
            root = root,
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        session.load()
        return Triple(session, repository, unit)
    }

    @Test
    fun `load exposes the immutable project`() {
        val (session, _, _) = fixture()
        val state = session.state.value
        assertFalse(state.loading)
        assertEquals(1, state.project.units.size)
        assertEquals("u1", state.project.units.single().id.value)
    }

    @Test
    fun `opening a unit is keyed by identity and title is derived`() {
        val (session, _, unit) = fixture()
        session.openDocument(ProjectPath.require("units/a/tank.json"))
        val state = session.state.value
        assertEquals(DocumentKey.Unit(unit.id), state.active)
        assertEquals("tank", state.tabs().single().title)
        assertEquals(ProjectPath.require("units/a/tank.json"), state.selectedPath)
    }

    @Test
    fun `editing marks dirty and save clears the exact revision`() {
        val (session, repository, unit) = fixture()
        session.openDocument(ProjectPath.require("units/a/tank.json"))
        session.editUnit(unit.id) { document ->
            UnitDocumentEditor.addSection(document, "turret_1")
        }
        val key = DocumentKey.Unit(unit.id)
        assertTrue(session.state.value.isDirty(key))
        runBlocking { session.flush() }
        assertFalse(session.state.value.isDirty(key))
        assertEquals(1, repository.writtenUnits.size)
        assertTrue(repository.writtenUnits.single().second.document.section("turret_1") != null)
    }

    @Test
    fun `blank property rows are dropped before save`() {
        val (session, repository, unit) = fixture()
        session.editUnit(unit.id) { document ->
            val core = document.sections.first { it.name == "core" }
            UnitDocumentEditor.addProperty(document, core.id)
        }
        runBlocking { session.flush() }
        val written = repository.writtenUnits.single().second.document
        val core = written.sections.first { it.name == "core" }
        assertTrue(core.properties.none { it.key.isBlank() && it.value.isBlank() })
    }

    @Test
    fun `renaming a unit keeps the tab key and changes only the path`() {
        val (session, repository, unit) = fixture()
        val path = ProjectPath.require("units/a/tank.json")
        session.openDocument(path)
        session.renamePath(path, "renamed", isDirectory = false)

        assertEquals(1, repository.moves.size)
        assertEquals(ProjectPath.require("units/a/renamed.json"), repository.moves.single().second)
        val state = session.state.value
        assertEquals(DocumentKey.Unit(unit.id), state.active)
        assertEquals(ProjectPath.require("units/a/renamed.json"), state.project.unitById[unit.id]?.path)
        assertEquals(ProjectPath.require("units/a/renamed.json"), state.selectedPath)
    }

    @Test
    fun `deleting a unit closes its tab and removes the entry`() {
        val (session, repository, unit) = fixture()
        val path = ProjectPath.require("units/a/tank.json")
        session.openDocument(path)
        session.deletePath(path)

        assertEquals(path, repository.backups.single())
        assertNull(session.state.value.project.unitById[unit.id])
        assertTrue(session.state.value.open.isEmpty())
        assertNull(session.state.value.active)
    }

    @Test
    fun `dropped image is copied into images and indexed`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-drop-").resolve("body.png")
        Files.writeString(source, "png")

        val result = session.importResources(listOf(source))

        assertEquals(listOf(ProjectPath.require("images/body.png")), result.added)
        assertTrue(result.rejected.isEmpty())
        assertTrue(session.state.value.project.entries.containsKey(ProjectPath.require("images/body.png")))
        assertEquals(source to ProjectPath.require("images/body.png"), repository.copied.single())
    }

    @Test
    fun `unsupported dropped file is rejected without copying`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-drop-").resolve("notes.txt")
        Files.writeString(source, "text")

        val result = session.importResources(listOf(source))

        assertTrue(result.added.isEmpty())
        assertEquals(ResourceRejectReason.UNSUPPORTED, result.rejected.single().reason)
        assertTrue(repository.copied.isEmpty())
    }

    @Test
    fun `resource name collisions get a suffix`() = runBlocking {
        val (session, repository, _) = fixture()
        val first = Files.createTempDirectory("rwmd-drop-")
            .resolve("body.png")
            .also { Files.writeString(it, "1") }
        val second = Files.createTempDirectory("rwmd-drop-")
            .resolve("body.png")
            .also { Files.writeString(it, "2") }

        val result = session.importResources(listOf(first, second))

        assertEquals(
            listOf(ProjectPath.require("images/body.png"), ProjectPath.require("images/body-2.png")),
            result.added,
        )
        assertEquals(2, repository.copied.size)
    }

    @Test
    fun `dropped ini is converted to json ir below units`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-tree-drop-").resolve("tank.ini")
        Files.writeString(
            source,
            """
                [core]
                name: dropped-tank
                [comment_metadata]
                uuid: u2
            """.trimIndent(),
        )

        val result = session.importDroppedFiles(listOf(source))

        val target = ProjectPath.require("units/tank.json")
        assertEquals(listOf(target), result.converted)
        assertTrue(result.added.isEmpty())
        assertTrue(result.rejected.isEmpty())
        val entry = assertIs<ProjectEntry.Unit>(session.state.value.project.entries[target])
        assertEquals("u2", entry.id.value)
        assertEquals(
            "dropped-tank",
            entry.document.sections.first { it.name == "core" }
                .properties.first { it.key == "name" }.value,
        )
        assertEquals(target, repository.writtenUnits.single().first)
        assertEquals(entry, repository.writtenUnits.single().second)
        assertEquals(target, session.state.value.selectedPath)
    }

    @Test
    fun `dropped resources honour the hovered tree directory`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-tree-drop-").resolve("body.png")
        Files.writeString(source, "png")

        val result = session.importDroppedFiles(
            listOf(source),
            targetDirectory = ProjectPath.require("units/a"),
        )

        val target = ProjectPath.require("units/a/body.png")
        assertEquals(listOf(target), result.added)
        assertTrue(result.converted.isEmpty())
        assertTrue(result.rejected.isEmpty())
        assertEquals(source to target, repository.copied.single())
        assertTrue(session.state.value.project.entries.containsKey(target))
    }

    @Test
    fun `tree drop without a directory routes resources by kind`() = runBlocking {
        val (session, repository, _) = fixture()
        val directory = Files.createTempDirectory("rwmd-tree-drop-")
        val image = directory.resolve("body.png").also { Files.writeString(it, "png") }
        val audio = directory.resolve("theme.ogg").also { Files.writeString(it, "ogg") }
        val ini = directory.resolve("dropped.ini").also {
            Files.writeString(it, "[core]\nname: dropped\n")
        }

        val result = session.importDroppedFiles(listOf(image, audio, ini))

        assertEquals(
            listOf(
                ProjectPath.require("images/body.png"),
                ProjectPath.require("audio/theme.ogg"),
            ),
            result.added,
        )
        assertEquals(listOf(ProjectPath.require("units/dropped.json")), result.converted)
        assertTrue(result.rejected.isEmpty())
        assertEquals(3, repository.copied.size + repository.writtenUnits.size)
    }

    @Test
    fun `ini dropped outside units is rejected without writing`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-tree-drop-").resolve("tank.ini")
        Files.writeString(source, "[core]\nname: tank\n")

        val result = session.importDroppedFiles(
            listOf(source),
            targetDirectory = ProjectPath.require("images"),
        )

        assertTrue(result.converted.isEmpty())
        assertEquals(ResourceRejectReason.WRONG_DIRECTORY, result.rejected.single().reason)
        assertTrue(repository.writtenUnits.isEmpty())
    }

    @Test
    fun `malformed dropped ini reports a conversion failure`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-tree-drop-").resolve("broken.ini")
        Files.writeString(source, "name: outside-a-section\n")

        val result = session.importDroppedFiles(listOf(source))

        assertTrue(result.converted.isEmpty())
        val rejected = result.rejected.single()
        assertEquals(ResourceRejectReason.CONVERSION_FAILED, rejected.reason)
        assertTrue(rejected.detail.orEmpty().contains("C002"))
        assertTrue(repository.writtenUnits.isEmpty())
    }

    @Test
    fun `duplicate ini uuid gets a fresh identity and path suffix`() = runBlocking {
        val (session, repository, _) = fixture()
        val source = Files.createTempDirectory("rwmd-tree-drop-").resolve("tank.ini")
        Files.writeString(
            source,
            """
                [core]
                name: duplicate
                [comment_metadata]
                uuid: u1
            """.trimIndent(),
        )

        val result = session.importDroppedFiles(
            listOf(source),
            targetDirectory = ProjectPath.require("units/a"),
        )

        val target = ProjectPath.require("units/a/tank-2.json")
        assertEquals(listOf(target), result.converted)
        val entry = assertIs<ProjectEntry.Unit>(session.state.value.project.entries[target])
        assertTrue(entry.id.value != "u1")
        assertEquals(target, repository.writtenUnits.single().first)
    }

    @Test
    fun `new unit and folder are added to the model and selected`() {
        val (session, repository, _) = fixture()
        session.addUnit(ProjectPath.require("units"), "new-unit")
        assertEquals(2, session.state.value.project.units.size)
        val active = assertIs<DocumentKey.Unit>(session.state.value.active)
        assertFalse(session.state.value.isDirty(active))
        assertTrue(repository.writtenUnits.any { it.first.value.endsWith("new-unit.json") })

        session.createFolder(ProjectPath.require("units"), "empty")
        assertTrue(session.state.value.project.emptyDirectories.contains(ProjectPath.require("units/empty")))
        assertEquals(1, repository.directories.size)
    }
}

private class FakeRepository(
    private val loaded: LoadedProject,
) : ProjectRepository {
    val writtenUnits = mutableListOf<Pair<ProjectPath, ProjectEntry.Unit>>()
    val writtenTexts = mutableListOf<Pair<ProjectPath, String>>()
    val writtenModInfo = mutableListOf<ModInfo>()
    val moves = mutableListOf<Pair<ProjectPath, ProjectPath>>()
    val backups = mutableListOf<ProjectPath>()
    val directories = mutableListOf<ProjectPath>()
    val copied = mutableListOf<Pair<Path, ProjectPath>>()

    override suspend fun load(projectPath: String): LoadedProject = loaded

    override suspend fun createProject(request: NewProjectRequest): LoadedProject = loaded

    override suspend fun writeUnit(root: Path, path: ProjectPath, unit: ProjectEntry.Unit) {
        writtenUnits += path to unit
    }

    override suspend fun writeModInfo(root: Path, info: ModInfo) {
        writtenModInfo += info
    }

    override suspend fun writeText(root: Path, path: ProjectPath, content: String) {
        writtenTexts += path to content
    }

    override suspend fun readText(root: Path, path: ProjectPath): String = ""

    override suspend fun move(root: Path, from: ProjectPath, to: ProjectPath) {
        moves += from to to
    }

    override suspend fun backup(root: Path, path: ProjectPath): ProjectPath {
        backups += path
        return ProjectPath.require("${path.value}.removed")
    }

    override suspend fun createDirectory(root: Path, path: ProjectPath) {
        directories += path
    }

    override suspend fun copyFile(source: Path, root: Path, target: ProjectPath) {
        copied += source to target
    }

    override suspend fun importRwmod(source: Path, target: Path): ExistingModImportResult {
        error("not used")
    }

    override suspend fun exportRwmod(project: ModProject, root: Path, target: Path) = Unit

    override suspend fun validate(projectPath: String): ProjectValidation = ProjectValidation(true)

    override fun projectDisplayName(projectPath: String): String = "Test"
}
