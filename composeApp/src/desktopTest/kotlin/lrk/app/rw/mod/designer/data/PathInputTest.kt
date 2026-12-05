package lrk.app.rw.mod.designer.data

import kotlin.test.Test
import kotlin.test.assertEquals

class PathInputTest {
    @Test
    fun `strips quotes copied from Windows Explorer`() {
        assertEquals(
            "C:\\mods\\my mod",
            "\"C:\\mods\\my mod\"".normalizePathInput(),
        )
    }

    @Test
    fun `keeps a normal path unchanged`() {
        assertEquals("/home/user/my mod", "  /home/user/my mod  ".normalizePathInput())
    }
}
