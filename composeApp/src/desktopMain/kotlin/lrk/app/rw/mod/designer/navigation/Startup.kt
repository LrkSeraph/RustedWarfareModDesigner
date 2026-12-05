package lrk.app.rw.mod.designer.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lrk.app.rw.mod.designer.di.AppServices

sealed interface StartupState {
    data object Loading : StartupState

    data class Ready(
        val startRoute: AppRoute,
        val message: String? = null,
    ) : StartupState
}

/**
 * Decides the first Stage before NavDisplay is composed.
 *
 * This is deliberately a one-shot bootstrap, not a long-lived ViewModel: it only
 * reads configuration and validates the last project directory.
 */
suspend fun resolveStartup(services: AppServices): StartupState = withContext(Dispatchers.IO) {
    val lastPath = services.recentProjects.lastProjectPath()
        ?: return@withContext StartupState.Ready(IntroRoute)
    val validation = runCatching { services.repository.validate(lastPath) }
        .getOrElse { error ->
            return@withContext StartupState.Ready(
                IntroRoute,
                "无法读取上一次的工程：${error.message}",
            )
        }
    if (validation.usable) {
        StartupState.Ready(WorkspaceRoute(lastPath))
    } else {
        StartupState.Ready(
            IntroRoute,
            "上一次的工程不可用（${validation.reason ?: "未知原因"}），请重新打开或新建工程。",
        )
    }
}
