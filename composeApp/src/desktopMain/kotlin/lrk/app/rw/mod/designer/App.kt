package lrk.app.rw.mod.designer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.navigation.NavigationRoot
import lrk.app.rw.mod.designer.navigation.StartupState
import lrk.app.rw.mod.designer.navigation.resolveStartup
import lrk.app.rw.mod.designer.ui.stages.SplashStage
import lrk.app.rw.mod.designer.ui.theme.AppTheme

@Composable
fun App(onExit: () -> Unit = {}) {
    // Light is the product default. System-theme following is intentionally
    // paused; RWMD_THEME remains an explicit manual override for screenshots.
    val darkTheme = System.getenv("RWMD_THEME")?.equals("dark", ignoreCase = true) == true
    AppTheme(darkTheme = darkTheme) {
        val services = remember { AppServices.create() }
        var startup by remember { mutableStateOf<StartupState>(StartupState.Loading) }

        LaunchedEffect(services) {
            startup = resolveStartup(services)
        }

        when (val state = startup) {
            StartupState.Loading -> SplashStage(message = "正在恢复上一次的工程…")
            is StartupState.Ready -> NavigationRoot(
                services = services,
                startRoute = state.startRoute,
                initialMessage = state.message,
                onExit = onExit,
            )
        }
    }
}
