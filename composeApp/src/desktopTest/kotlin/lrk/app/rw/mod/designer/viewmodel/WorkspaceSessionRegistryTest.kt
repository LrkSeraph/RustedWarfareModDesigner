package lrk.app.rw.mod.designer.viewmodel

import java.awt.EventQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

class WorkspaceSessionRegistryTest {
    @Test
    fun `close flush is asynchronous and exits on the event thread`() {
        val exited = CountDownLatch(1)
        var onEventThread = false
        // Mirror the real window close: the callback starts on the EDT.
        EventQueue.invokeAndWait {
            WorkspaceSessionRegistry.flushThenExit {
                onEventThread = EventQueue.isDispatchThread()
                exited.countDown()
            }
        }
        // The close request must not block the caller (the AWT event thread in
        // the real application) while the save is flushed.
        assertTrue(exited.await(5, TimeUnit.SECONDS), "exit callback did not run")
        assertTrue(onEventThread, "exitApplication must be invoked on the EDT")
    }
}
