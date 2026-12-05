package lrk.app.rw.mod.designer.di

import lrk.app.rw.mod.designer.data.FilePicker
import lrk.app.rw.mod.designer.data.LocalProjectRepository
import lrk.app.rw.mod.designer.data.ProjectRepository
import lrk.app.rw.mod.designer.data.RecentProjectStore
import lrk.app.rw.mod.designer.data.SwingFilePicker

/**
 * Manual composition root.
 *
 * A DI framework is unnecessary for a desktop app of this size; keeping the
 * object graph explicit also makes ViewModel construction in Nav3 entries easy.
 */
class AppServices private constructor(
    val repository: ProjectRepository,
    val picker: FilePicker,
    val recentProjects: RecentProjectStore,
) {
    companion object {
        fun create(): AppServices = AppServices(
            repository = LocalProjectRepository(),
            picker = SwingFilePicker(),
            recentProjects = RecentProjectStore(),
        )

        /** Constructor for tests: swap the repository or picker with fakes. */
        fun forTesting(
            repository: ProjectRepository,
            picker: FilePicker = SwingFilePicker(),
            recentProjects: RecentProjectStore = RecentProjectStore(),
        ): AppServices = AppServices(repository, picker, recentProjects)
    }
}
