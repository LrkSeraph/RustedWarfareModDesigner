package lrk.app.rw.mod.designer.ui.preview

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import lrk.lib.mod_core.model.ProjectPath
import org.jetbrains.skia.Surface

class UnitAssetStoreTest {
    private lateinit var root: Path
    private lateinit var kit: Path
    private lateinit var store: UnitAssetStore

    private val tank = ProjectPath.require("units/tank/tank.json")

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("rwmd-asset-store-")
        kit = Files.createTempDirectory("rwmd-asset-kit-")
        store = UnitAssetStore(root, kit)
    }

    @AfterTest
    fun tearDown() {
        root.toFile().deleteRecursively()
        kit.toFile().deleteRecursively()
    }

    @Test
    fun `plain image resolves only beside the unit ini`() {
        writePng(root, "images/body.png")
        assertNull(store.loadImage("body.png", tank))

        writePng(root, "units/tank/body.png")
        assertNotNull(store.loadImage("body.png", tank))
    }

    @Test
    fun `root image resolves only against the project root`() {
        writePng(root, "images/body.png")
        assertNull(store.loadImage("ROOT:body.png", tank))
        assertNotNull(store.loadImage("ROOT:images/body.png", tank))
    }

    @Test
    fun `root image does not borrow a built-in kit image`() {
        writePng(kit, "units/body.png")

        assertNull(store.loadImage("ROOT:body.png", tank))
        assertNotNull(store.loadImage("CORE:body.png", tank))
    }

    @Test
    fun `shared and core keep their game asset roots`() {
        writePng(kit, "units/shared/glow.png")
        writePng(kit, "units/turrets/top.png")

        assertNotNull(store.loadImage("SHARED:glow.png", tank))
        assertNotNull(store.loadImage("CORE:turrets/top.png", tank))
    }

    @Test
    fun `shadow wrapper loads the anchored image`() {
        writePng(root, "images/body.png")
        assertNotNull(store.loadImage("SHADOW:ROOT:images/body.png", tank))
    }

    @Test
    fun `matching is case insensitive and traversal is rejected`() {
        writePng(root, "Images/Body.PNG")

        assertNotNull(store.loadImage("ROOT:images/body.png", tank))
        assertNull(store.loadImage("ROOT:../body.png", tank))
        assertNull(store.loadImage("/etc/passwd", tank))
    }

    @Test
    fun `kit units use the kit unit directory as root`() {
        writePng(kit, "units/foo.png")
        val kitStore = UnitAssetStore(kit, kit, kit.resolve("units"))

        assertNotNull(kitStore.loadImage("ROOT:foo.png", ProjectPath.require("units/tank/tank.ini")))
    }

    private fun writePng(base: Path, relative: String) {
        val file = base.resolve(relative)
        file.parent?.createDirectories()
        val data = Surface.makeRasterN32Premul(2, 2)
            .makeImageSnapshot()
            .encodeToData()
            ?: error("cannot encode test PNG")
        Files.write(file, data.bytes)
    }
}
