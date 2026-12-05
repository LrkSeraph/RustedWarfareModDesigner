package lrk.app.rw.mod.designer.viewmodel

import java.awt.EventQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tracks the active workspace so the desktop window can flush pending edits
 * before the process exits.
 */
object WorkspaceSessionRegistry {
    @Volatile
    private var current: WorkspaceViewModel? = null

    /**
     * Close requests arrive on the AWT event dispatch thread. Blocking that
     * thread with `runBlocking` deadlocks when an autosave is in flight: the
     * save coroutine is suspended on Main and needs the EDT to resume while
     * holding the save mutex. Flush on an IO coroutine instead, then hop back
     * to the EDT for `exitApplication`.
     */
    private val exitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var closing = false

    fun attach(viewModel: WorkspaceViewModel) {
        current = viewModel
    }

    fun detach(viewModel: WorkspaceViewModel) {
        if (current === viewModel) current = null
    }

    /**
     * Flushes once and calls [onExit] on the AWT event thread. Repeated close
     * clicks while the flush is running are ignored.
     */
    fun flushThenExit(onExit: () -> Unit) {
        synchronized(this) {
            if (closing) return
            closing = true
        }
        val viewModel = current
        exitScope.launch {
            if (viewModel != null) {
                // Do not let a broken/stuck save keep the window alive forever.
                try {
                    withTimeoutOrNull(15_000) { viewModel.flushSave() }
                } catch (_: Throwable) {
                    // Still exit: refusing to close is worse than a failed flush.
                }
            }
            EventQueue.invokeLater { onExit() }
        }
    }
}
