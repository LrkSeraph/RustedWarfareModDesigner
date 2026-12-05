package lrk.app.rw.mod.designer.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.ui.stages.IntroStage
import lrk.app.rw.mod.designer.ui.stages.WorkspaceStage
import lrk.app.rw.mod.designer.viewmodel.IntroViewModel
import lrk.app.rw.mod.designer.viewmodel.WorkspaceViewModel

@Composable
fun NavigationRoot(
    services: AppServices,
    startRoute: AppRoute,
    initialMessage: String?,
    onExit: () -> Unit,
) {
    val backStack = rememberNavBackStack(AppNavConfiguration, startRoute)
    var introMessage by remember { mutableStateOf(initialMessage) }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
                introMessage = null
            }
        },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<IntroRoute> {
                val introViewModel: IntroViewModel = viewModel {
                    IntroViewModel(services)
                }
                IntroStage(
                    services = services,
                    viewModel = introViewModel,
                    initialMessage = introMessage,
                    onOpenProject = { path ->
                        introMessage = null
                        backStack.clear()
                        backStack.add(WorkspaceRoute(path))
                    },
                )
            }
            entry<WorkspaceRoute> { route ->
                val workspaceViewModel: WorkspaceViewModel = viewModel(key = route.projectPath) {
                    WorkspaceViewModel(services, route.projectPath)
                }
                WorkspaceStage(
                    services = services,
                    viewModel = workspaceViewModel,
                    onOpenProject = { path ->
                        backStack.clear()
                        backStack.add(WorkspaceRoute(path))
                    },
                    onCloseProject = {
                        backStack.clear()
                        backStack.add(IntroRoute)
                    },
                    onExit = onExit,
                )
            }
        },
    )
}
