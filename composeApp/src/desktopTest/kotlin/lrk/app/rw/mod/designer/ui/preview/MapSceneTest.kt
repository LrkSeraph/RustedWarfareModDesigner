package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json

class MapSceneTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `manifest decodes anchors relative to the crop`() {
        val manifest = json.decodeFromString<MapManifest>(
            """
            {
              "schema": 1,
              "map": "Big Island (2p)",
              "source": "assets/maps/skirmish/[p2]Big Island (2p).tmx",
              "tileSize": 20,
              "mapWidth": 180,
              "mapHeight": 180,
              "crop": { "x": 730, "y": 1110, "width": 1200, "height": 1200 },
              "anchors": {
                "land": { "x": 640, "y": 700, "tileX": 68, "tileY": 90, "clearance": 4, "cameraX": 620, "cameraY": 720 },
                "air": { "x": 600, "y": 620, "tileX": 66, "tileY": 86, "clearance": 0 },
                "water": { "x": 580, "y": 540, "tileX": 65, "tileY": 82, "clearance": 3 }
              }
            }
            """.trimIndent(),
        )
        assertEquals("Big Island (2p)", manifest.map)
        assertEquals(1200, manifest.crop.width)
        assertEquals(640f, manifest.anchors.getValue("land").x)
        assertEquals(90, manifest.anchors.getValue("land").tileY)
        assertEquals(620f, manifest.anchors.getValue("land").cameraX)
    }

    @Test
    fun `camera can be shifted away from the unit anchor`() {
        val anchor = MapAnchor(100f, 100f, cameraX = 80f, cameraY = 120f)
        assertEquals(80f, anchor.viewX)
        assertEquals(120f, anchor.viewY)
        assertEquals(100f, MapAnchor(100f, 100f).viewX)
    }

    @Test
    fun `scene falls back between anchor kinds`() {
        val scene = MapScene(
            mapName = "test",
            source = "test.tmx",
            image = VisualTexture("test.png", testBitmap()),
            tileSize = 20,
            mapWidth = 10,
            mapHeight = 10,
            crop = MapCrop(0, 0, 200, 200),
            anchors = mapOf(
                MapAnchorKind.LAND to MapAnchor(100f, 100f),
                MapAnchorKind.WATER to MapAnchor(120f, 120f),
            ),
        )
        assertEquals(MapAnchor(120f, 120f), scene.anchor(MapAnchorKind.UNDERWATER))
        assertEquals(MapAnchor(100f, 100f), scene.anchor(MapAnchorKind.AIR))
        assertNull(
            MapScene(
                mapName = "empty",
                source = "",
                image = VisualTexture("test.png", testBitmap()),
                tileSize = 20,
                mapWidth = 10,
                mapHeight = 10,
                crop = MapCrop(),
                anchors = emptyMap(),
            ).anchor(MapAnchorKind.LAND),
        )
        assertNotNull(scene.anchor(MapAnchorKind.LAND))
    }

    private fun testBitmap(): ImageBitmap =
        org.jetbrains.skia.Surface.makeRasterN32Premul(4, 4)
            .makeImageSnapshot()
            .toComposeImageBitmap()
}
