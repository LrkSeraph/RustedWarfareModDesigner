@file:JvmName("Main")

package lrk.app.rw.mod.designer

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import lrk.app.rw.mod.designer.log.Log
import lrk.app.rw.mod.designer.storage.AppConfig
import lrk.app.rw.mod.designer.viewmodel.WorkspaceSessionRegistry
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.app_name

fun main() {
    Log.initialize()
    AppConfig.initialize()

    application(exitProcessOnExit = true) {
        val windowState = rememberWindowState(
            position = WindowPosition.Aligned(Alignment.Center),
            size = DpSize(1440.dp, 810.dp),
        )
        Window(
            onCloseRequest = {
                WorkspaceSessionRegistry.flushThenExit { exitApplication() }
            },
            state = windowState,
            title = System.getenv("RWMD_WINDOW_TITLE")?.takeIf { it.isNotBlank() }
                ?: stringResource(Res.string.app_name),
        ) {
            App(onExit = ::exitApplication)
        }
    }
}
