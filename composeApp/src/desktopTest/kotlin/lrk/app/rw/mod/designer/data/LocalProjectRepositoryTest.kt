package lrk.app.rw.mod.designer.data

import kotlinx.coroutines.runBlocking
import lrk.app.rw.mod.designer.model.NewProjectRequest
import java.nio.file.Files
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalProjectRepositoryTest {
    @Test
    fun `creates and loads an empty project`() = runBlocking {
        val parent = Files.createTempDirectory("rwmd-repo-")
        val projectPath = parent.resolve("my-mod")
        val repository = LocalProjectRepository()

        val loaded = repository.createProject(
            NewProjectRequest(
                name = "My Mod",
                path = projectPath.toString(),
                description = "test",
            ),
        )

        assertEquals("My Mod", loaded.project.info.title)
        assertTrue(projectPath.resolve("mod-info.txt").exists())
        assertTrue(projectPath.resolve("units").isDirectory())
        assertTrue(loaded.project.units.isEmpty())
        assertTrue(loaded.success)

        val validation = repository.validate(projectPath.toString())
        assertTrue(validation.usable)
        assertFalse(repository.validate(parent.resolve("missing").toString()).usable)
    }
}
