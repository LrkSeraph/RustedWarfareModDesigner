package lrk.app.rw.mod.designer.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class AppRouteTest {
    @Test
    fun introPathRoundTrip() {
        assertEquals(IntroRoute, appRouteFromPath(IntroRoute.path))
    }

    @Test
    fun workspacePathRoundTripWithUnicodeAndSpaces() {
        val route = WorkspaceRoute("/home/user/我的 工程/mod")
        val parsed = appRouteFromPath(route.path)
        assertIs<WorkspaceRoute>(parsed)
        assertEquals(route.projectPath, parsed.projectPath)
    }
}
