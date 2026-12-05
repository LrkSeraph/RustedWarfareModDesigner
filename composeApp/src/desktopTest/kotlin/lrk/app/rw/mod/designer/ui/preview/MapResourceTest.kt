package lrk.app.rw.mod.designer.ui.preview

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class MapResourceTest {
    @Test
    fun `bundled map scene loads from the kit`() = runBlocking {
        val scene = UnitPreviewRepository.loadMap(Files.createTempDirectory("rwmd-map-test-"))
        assertNotNull(scene)
        assertEquals("[p2]Big Island (2p)", scene.mapName)
        assertEquals(1200, scene.image.width)
        assertEquals(1200, scene.image.height)
        assertNotNull(scene.anchor(MapAnchorKind.LAND))
        assertNotNull(scene.anchor(MapAnchorKind.WATER))
        assertTrue(scene.anchors.keys.containsAll(setOf(MapAnchorKind.LAND, MapAnchorKind.AIR, MapAnchorKind.WATER)))
    }
}
