package lrk.app.rw.mod.designer.ui.preview

import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import rustedwarfaremoddesigner.composeapp.generated.resources.Res

class UnitKitResourceTest {
    @Test
    fun `unit kit zip is packaged with runtime assets`() = runBlocking {
        val bytes = Res.readBytes("files/unit-kit.zip")
        assertTrue(bytes.size > 1_000_000, "expected the full kit, got ${bytes.size} bytes")

        val entries = mutableSetOf<String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries += entry.name
                zip.closeEntry()
            }
        }
        assertTrue("manifest.json" in entries)
        assertTrue("units/tanks/tank.ini" in entries)
        assertTrue("units/tanks/tank.png" in entries)
        assertTrue("units/shared" in entries || entries.any { it.startsWith("units/shared/") })
        assertTrue("effects/light_50.png" in entries)
        assertTrue("background/longgrass.png" in entries)
        assertTrue("background/shallowwater.png" in entries)
        assertTrue("maps/big-island/terrain.png" in entries)
        assertTrue("maps/big-island/map.json" in entries)
    }
}
