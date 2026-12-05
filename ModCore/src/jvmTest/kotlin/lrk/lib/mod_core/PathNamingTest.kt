package lrk.lib.mod_core

import kotlin.test.Test
import kotlin.test.assertEquals
import lrk.lib.mod_core.importer.PathNaming

class PathNamingTest {
    @Test
    fun `import sanitizes Windows device names and trailing dots`() {
        assertEquals("_CON", PathNaming.sanitizeStem("CON"))
        assertEquals("_aux", PathNaming.sanitizeStem("aux"))
        assertEquals("tank", PathNaming.sanitizeStem("tank."))
        assertEquals("_COM1.png", PathNaming.sanitizeFileName("COM1.png"))
        assertEquals("body.png", PathNaming.sanitizeFileName("body.png"))
    }
}
