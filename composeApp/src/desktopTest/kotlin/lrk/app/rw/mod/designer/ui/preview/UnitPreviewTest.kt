package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.model.ProjectPath

class UnitPreviewTest {
    @Test
    fun `builder derives frame size scale and turret`() {
        val visual = build(
            """
            [core]
            name: test_tank
            [graphics]
            total_frames: 3
            image: body.png
            image_turret: turret.png
            image_shadow: AUTO
            imageScale: 0.8
            turretImageScale: 0.5
            [attack]
            canAttack: true
            maxAttackRange: 130
            [turret_1]
            x: 0
            y: 10
            barrelY: 20
            projectile: 1
            [projectile_1]
            speed: 5
            frame: 2
            """.trimIndent(),
        )

        assertEquals("test_tank", visual.name)
        assertEquals(3, visual.totalFrames)
        assertEquals(16, visual.frameWidth)
        assertEquals(30, visual.frameHeight)
        assertEquals(3, visual.columns)
        assertEquals(0.8f, visual.bodyScale)
        assertEquals(0.5f, visual.turretScale)
        assertEquals(1, visual.turrets.size)
        assertEquals(10f, visual.turrets.single().y)
        assertEquals(20f, visual.turrets.single().barrelY)
        assertNotNull(visual.turrets.single().image)
        assertEquals(2, visual.projectiles.getValue("1").frame)
        assertTrue(visual.capabilities.canAttack)
    }

    @Test
    fun `missing body image fails the build instead of rendering a placeholder`() {
        val document = when (val result = UnitsIniToJsonConverter.convert(
            """
            [graphics]
            image: body.png
            """.trimIndent(),
        )) {
            is ConversionResult.Success -> result.value.document
            is ConversionResult.Failure -> error("fixture does not parse: ${result.issues}")
        }
        val reader = object : VisualAssetReader {
            override fun loadImage(raw: String, unitPath: ProjectPath): VisualTexture? = null
            override fun loadKitImage(path: String): VisualTexture? = null
        }

        val error = assertFailsWith<VisualBuildException> {
            UnitVisualBuilder(reader).build(document, ProjectPath.require("units/test/test.json"))
        }
        assertTrue(error.message.orEmpty().contains("body.png"))
    }

    @Test
    fun `frame source wraps into rows`() {
        val visual = build(
            """
            [graphics]
            total_frames: 3
            frame_width: 16
            frame_height: 30
            image: body.png
            """.trimIndent(),
            bodyWidth = 32,
            bodyHeight = 60,
        )
        assertEquals(3, visual.totalFrames)
        assertEquals(2, visual.columns)
        assertEquals(listOf(16, 0, 16, 30), visual.frameSource(1).toList())
        assertEquals(listOf(0, 30, 16, 30), visual.frameSource(2).toList())
    }

    @Test
    fun `attack pose produces a target and turret angle`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: true
            maxAttackRange: 200
            [turret_1]
            x: 0
            y: 0
            """.trimIndent(),
        )
        val pose = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK, zoom = 2f),
            Size(800f, 600f),
        )
        assertNotNull(pose.targetLocal)
        assertEquals(-35f, pose.targetAngle)
        assertEquals(-35f, pose.turretAngles.single())
    }

    @Test
    fun `named projectile sections stay attached to turrets`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: true
            [turret_1]
            x: 0
            y: 0
            projectile: main
            shoot_flame: small
            [projectile_main]
            speed: 9
            frame: 4
            instant: true
            laserEffect: true
            color: #42f2f5
            """.trimIndent(),
        )
        assertEquals("main", visual.turrets.single().projectileKey)
        assertEquals(4, visual.projectiles.getValue("main").frame)
        assertEquals(9f, visual.projectiles.getValue("main").speed)
        assertTrue(visual.projectiles.getValue("main").instant)
        assertTrue(visual.projectiles.getValue("main").laserEffect)
        assertEquals(0xFF42F2F5.toInt(), visual.projectiles.getValue("main").color)
    }

    @Test
    fun `air units bob around target height`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [movement]
            movementType: AIR
            targetHeight: 20
            targetHeightDrift: 3
            """.trimIndent(),
        )
        val first = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC, timeSeconds = 0f),
            Size(800f, 600f),
        )
        val second = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC, timeSeconds = 0.65f),
            Size(800f, 600f),
        )
        assertTrue(first.altitude in 17f..23f)
        assertTrue(second.altitude in 17f..23f)
        assertTrue(first.altitude != second.altitude)
    }

    @Test
    fun `bomber-style unit lands when idle and takes off for movement`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [movement]
            movementType: AIR
            landOnGround: onlyIdle
            """.trimIndent(),
        )
        val idle = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC),
            Size(800f, 600f),
        )
        val moving = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.MOVE, timeSeconds = 1f),
            Size(800f, 600f),
        )
        assertEquals(0f, idle.altitude)
        assertTrue(moving.altitude > 0f)
        assertTrue(visual.targetHeight > 0f)
        assertEquals(GroundingMode.ON_IDLE, visual.groundingMode)
    }

    @Test
    fun `air units without landOnGround stay airborne when idle`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [movement]
            movementType: AIR
            targetHeight: 18
            """.trimIndent(),
        )
        val idle = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC),
            Size(800f, 600f),
        )
        assertTrue(idle.altitude > 0f)
    }

    @Test
    fun `only turrets that can engage a land target aim and fire`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: true
            canAttackLandUnits: true
            canAttackFlyingUnits: true
            canAttackUnderwaterUnits: false
            maxAttackRange: 400
            [turret_1]
            x: 0
            y: 0
            projectile: 1
            [turret_2]
            x: 0
            y: 20
            projectile: 1
            [turret_3]
            x: 0
            y: -20
            projectile: 1
            canAttackLandUnits: false
            canAttackFlyingUnits: true
            [projectile_1]
            speed: 5
            """.trimIndent(),
        )
        val pose = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK, targetKind = AttackTargetKind.LAND),
            Size(800f, 600f),
        )
        assertEquals(-35f, pose.turretAngles[0])
        assertTrue(pose.turretAngles[1] != pose.turretAngles[0])
        assertEquals(0f, pose.turretAngles[2])
        assertTrue(visual.turrets[0].canAttack(AttackTargetKind.LAND))
        assertTrue(!visual.turrets[2].canAttack(AttackTargetKind.LAND))
        assertTrue(visual.turrets[2].canAttack(AttackTargetKind.AIR))
    }

    @Test
    fun `turret copyFrom inherits targeting flags`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: true
            canAttackLandUnits: true
            [turret_1]
            x: 0
            y: 0
            canShoot: false
            canAttackLandUnits: false
            canAttackFlyingUnits: true
            canAttackUnderwaterUnits: false
            [turret_2]
            copyFrom: 1
            x: 0
            y: 10
            projectile: 1
            """.trimIndent(),
        )
        assertEquals(2, visual.turrets.size)
        assertTrue(!visual.turrets[1].canAttackLand)
        assertTrue(visual.turrets[1].canAttackAir)
        assertTrue(!visual.turrets[1].canAttackUnderwater)
        assertTrue(visual.turrets[1].canShoot)
    }

    @Test
    fun `water units get a water terrain and submarines stay below the surface`() {
        val surface = build(
            """
            [graphics]
            image: body.png
            [movement]
            movementType: WATER
            """.trimIndent(),
        )
        val submarine = build(
            """
            [graphics]
            image: body.png
            [movement]
            movementType: WATER
            targetHeight: -8
            """.trimIndent(),
        )
        assertEquals(TerrainKind.WATER, surface.terrainKind)
        assertTrue(!surface.underwater)
        assertTrue(submarine.underwater)
        val pose = UnitRenderer.computePose(
            submarine,
            UnitRenderOptions(mode = PreviewMode.STATIC),
            Size(800f, 600f),
        )
        assertEquals(-8f, pose.altitude)
    }

    @Test
    fun `scene zoom scales the unit and keeps the target at the same screen distance`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [attack]
            canAttack: true
            maxAttackRange: 400
            [turret_1]
            x: 0
            y: 0
            """.trimIndent(),
        )
        val near = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK, zoom = 1f, unitScale = 4f),
            Size(800f, 600f),
        )
        val far = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK, zoom = 4f, unitScale = 4f),
            Size(800f, 600f),
        )
        val small = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK, zoom = 1f, unitScale = 2f),
            Size(800f, 600f),
        )
        val nearDistance = near.targetLocal!!.getDistance()
        val farDistance = far.targetLocal!!.getDistance()
        val smallDistance = small.targetLocal!!.getDistance()
        assertTrue(farDistance < nearDistance)
        assertEquals(nearDistance * 4f, farDistance * 16f, 0.5f)
        assertEquals(nearDistance * 4f, smallDistance * 2f, 0.5f)
        assertEquals(3f, UnitRenderOptions(unitScale = 4f, zoom = 0.75f).sceneScale())
        assertEquals(16f, UnitRenderOptions(unitScale = 4f, zoom = 4f).sceneScale())
    }

    @Test
    fun `fixed firing points the hull at the target`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: true
            isFixedFiring: true
            maxAttackRange: 300
            [turret_1]
            x: 0
            y: 0
            idleDir: 10
            """.trimIndent(),
        )
        val pose = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.ATTACK),
            Size(800f, 600f),
        )
        assertEquals(-35f, pose.bodyAngle)
        assertEquals(-25f, pose.turretAngles.single())
    }

    @Test
    fun `attack section supplies the default turret weapon`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [attack]
            canAttack: true
            turretSize: 18
            turretTurnSpeed: 2
            projectile: main
            shoot_flame: small
            shoot_light: #ffcc66
            [projectile_main]
            speed: 4
            """.trimIndent(),
        )
        val turret = visual.turrets.single()
        assertEquals(18f, turret.barrelY)
        assertEquals(2f, turret.turnSpeed)
        assertEquals("main", turret.projectileKey)
        assertEquals("small", turret.shootFlame)
        assertEquals(0xFFFFCC66.toInt(), turret.shootLightColor)
    }

    @Test
    fun `idle spin animates a parked turret`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [turret_1]
            x: 0
            y: 0
            idleSpin: 1.5
            """.trimIndent(),
        )
        val first = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC, timeSeconds = 0f),
            Size(800f, 600f),
        )
        val later = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.STATIC, timeSeconds = 1f),
            Size(800f, 600f),
        )
        assertTrue(first.turretAngles.single() != later.turretAngles.single())
    }

    @Test
    fun `world-fixed turrets do not inherit body rotation`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_turret: turret.png
            [attack]
            canAttack: false
            turretRotateWithBody: false
            [turret_1]
            x: 0
            y: 0
            """.trimIndent(),
        )
        val pose = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.MOVE, timeSeconds = 2f),
            Size(800f, 600f),
        )
        assertTrue(pose.bodyAngle != 0f)
        assertEquals(0f, pose.turretAngles.single())
    }

    @Test
    fun `melee flag is preserved`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            [attack]
            canAttack: true
            isMelee: true
            """.trimIndent(),
        )
        assertTrue(visual.melee)
    }

    @Test
    fun `back layer and full frame flag are loaded`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            image_back: back.png
            image_back_always_use_full_image: true
            """.trimIndent(),
        )
        assertNotNull(visual.back)
        assertTrue(visual.backFullFrame)
    }

    @Test
    fun `legacy animation scale keys are sampled`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            animation_idle_start: 0
            animation_idle_end: 0
            animation_idle_speed: 60
            animation_idle_scale_start: 1
            animation_idle_scale_end: 1.2
            """.trimIndent(),
        )
        val sample = visual.animations.getValue("idle").sample(0.5f, visual.defaultFrame)
        assertTrue(sample.scale > 1f)
    }

    @Test
    fun `map anchor follows movement type`() {
        val land = build("""
            [graphics]
            image: body.png
            """.trimIndent())
        val water = build("""
            [graphics]
            image: body.png
            [movement]
            movementType: WATER
            """.trimIndent())
        val underwater = build("""
            [graphics]
            image: body.png
            [movement]
            movementType: WATER
            targetHeight: -8
            """.trimIndent())
        val air = build("""
            [graphics]
            image: body.png
            [movement]
            movementType: AIR
            """.trimIndent())
        assertEquals(MapAnchorKind.LAND, land.mapAnchorKind)
        assertEquals(MapAnchorKind.WATER, water.mapAnchorKind)
        assertEquals(MapAnchorKind.UNDERWATER, underwater.mapAnchorKind)
        assertEquals(MapAnchorKind.AIR, air.mapAnchorKind)
    }

    @Test
    fun `render fingerprint ignores price edits`() {
        val first = build("""
            [core]
            price: 100
            [graphics]
            image: body.png
            """.trimIndent())
        val second = build("""
            [core]
            price: 250
            [graphics]
            image: body.png
            """.trimIndent())
        val third = build("""
            [core]
            price: 250
            [graphics]
            image: body.png
            imageScale: 0.5
            """.trimIndent())
        assertEquals(first.renderFingerprint, second.renderFingerprint)
        assertTrue(first.renderFingerprint != third.renderFingerprint)
    }

    @Test
    fun `move pose changes body direction and origin`() {
        val visual = build(
            """
            [graphics]
            image: body.png
            """.trimIndent(),
        )
        val pose = UnitRenderer.computePose(
            visual,
            UnitRenderOptions(mode = PreviewMode.MOVE, timeSeconds = 2f),
            Size(800f, 600f),
        )
        assertTrue(pose.origin != androidx.compose.ui.geometry.Offset(400f, 300f))
        assertTrue(pose.bodyAngle != 0f)
    }

    private fun build(ini: String, bodyWidth: Int = 48, bodyHeight: Int = 30): UnitVisual {
        val document = when (val result = UnitsIniToJsonConverter.convert(ini)) {
            is ConversionResult.Success -> result.value.document
            is ConversionResult.Failure -> error("fixture does not parse: ${result.issues}")
        }
        val reader = object : VisualAssetReader {
            override fun loadImage(raw: String, unitPath: ProjectPath): VisualTexture? {
                return when (raw) {
                    "body.png" -> VisualTexture("body.png", testBitmap(bodyWidth, bodyHeight))
                    "turret.png" -> VisualTexture("turret.png", testBitmap(10, 40))
                    "back.png" -> VisualTexture("back.png", testBitmap(20, 20))
                    "charge.png" -> VisualTexture("charge.png", testBitmap(20, 20))
                    else -> null
                }
            }

            override fun loadKitImage(path: String): VisualTexture? {
                return VisualTexture(path, testBitmap(20, 20))
            }
        }
        return UnitVisualBuilder(reader).build(
            document,
            ProjectPath.require("units/test/test.json"),
        )
    }

    private fun testBitmap(width: Int, height: Int): ImageBitmap =
        org.jetbrains.skia.Surface.makeRasterN32Premul(width, height)
            .makeImageSnapshot()
            .toComposeImageBitmap()
}
