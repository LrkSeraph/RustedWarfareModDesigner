package lrk.lib.mod_core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.preview.UnitEffectTrigger
import lrk.lib.mod_core.preview.UnitRenderInspector

class UnitRenderCapabilitiesTest {
    @Test
    fun `mobile tank with turret effects is fully described`() {
        val report = inspect(
            """
            [core]
            name: c_tank
            [graphics]
            image: tank.png
            image_turret: tank_turret.png
            total_frames: 3
            image_shadow: AUTO
            image_wreak: tank_dead.png
            animation_moving_start: 0
            animation_moving_end: 2
            animation_moving_speed: 1
            [attack]
            canAttack: true
            maxAttackRange: 130
            [movement]
            movementType: LAND
            moveSpeed: 1.1
            dustEffect: true
            [turret_1]
            x: 0
            y: 0
            shoot_flame: small
            shoot_light: #FFEECCCC
            projectile: 1
            [projectile_1]
            speed: 5
            [effect_muzzle]
            image: SHARED:light_25.png
            """.trimIndent(),
        )

        assertTrue(report.renderable)
        assertEquals("tank.png", report.bodyImage)
        assertEquals(3, report.bodyFrameCount)
        assertTrue(report.hasShadow)
        assertTrue(report.hasWreck)
        assertEquals(1, report.turretCount)
        assertEquals(1, report.visibleTurretCount)
        assertTrue(report.movable)
        assertEquals("LAND", report.movementType)
        assertTrue(report.canAttack)
        assertEquals(1, report.projectileCount)
        assertTrue(report.movingAnimation)
        assertTrue(UnitEffectTrigger.MUZZLE in report.effectTriggers)
        assertTrue(UnitEffectTrigger.MOVEMENT in report.effectTriggers)
        assertTrue(UnitEffectTrigger.CUSTOM in report.effectTriggers)
        assertTrue(report.effects.any { it.name == "small" })
        assertTrue(report.effects.any { it.name == "muzzle" })
    }

    @Test
    fun `missing body image is not renderable`() {
        val report = inspect(
            """
            [core]
            name: template
            [graphics]
            image: NONE
            """.trimIndent(),
        )
        assertFalse(report.renderable)
        assertTrue(report.issues.any { "image" in it })
        assertEquals(0, report.bodyFrameCount)
    }

    @Test
    fun `invisible and NONE turrets are not counted as visible`() {
        val report = inspect(
            """
            [graphics]
            image: body.png
            image_turret: NONE
            [attack]
            canAttack: true
            [turret_1]
            invisible: true
            [turret_2]
            image: NONE
            [turret_3]
            image: gun.png
            """.trimIndent(),
        )
        assertEquals(3, report.turretCount)
        assertEquals(1, report.visibleTurretCount)
        assertEquals(listOf("gun.png"), report.turretImages)
    }

    @Test
    fun `shoot light alone still marks a muzzle trigger`() {
        val report = inspect(
            """
            [graphics]
            image: body.png
            [turret_1]
            shoot_light: #FFFF0000
            """.trimIndent(),
        )
        assertTrue(UnitEffectTrigger.MUZZLE in report.effectTriggers)
        assertTrue(report.effects.isEmpty())
    }

    @Test
    fun `legs and spinners are counted separately`() {
        val report = inspect(
            """
            [graphics]
            image: body.png
            [leg_1]
            image_leg: leg.png
            [leg_2]
            image_leg: leg.png
            image_end: foot.png
            [arm_1]
            image_end: rotor.png
            spinRate: 30
            """.trimIndent(),
        )
        assertEquals(2, report.legCount)
        assertEquals(1, report.armCount)
        assertEquals(2, report.spinners)
    }

    private fun inspect(ini: String) = when (val result = UnitsIniToJsonConverter.convert(ini)) {
        is ConversionResult.Success -> UnitRenderInspector.inspect(result.value.document)
        is ConversionResult.Failure -> error("fixture does not parse: ${result.issues}")
    }
}
