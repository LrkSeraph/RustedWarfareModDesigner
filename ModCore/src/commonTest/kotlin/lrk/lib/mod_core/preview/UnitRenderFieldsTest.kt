package lrk.lib.mod_core.preview

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.model.UnitDocument

class UnitRenderFieldsTest {
    @Test
    fun `non-render edits keep the same fingerprint`() {
        val base = parse(
            """
            [core]
            name: tank
            price: 100
            maxHp: 200
            [graphics]
            image: tank.png
            imageScale: 0.8
            [attack]
            canAttack: true
            shoot_sound: cannon
            [ai]
            ai_considerSameAsBuilding: false
            [action_fire]
            text: Fire
            """.trimIndent(),
        )
        val edited = parse(
            """
            [core]
            name: tank
            price: 250
            maxHp: 400
            [graphics]
            image: tank.png
            imageScale: 0.8
            [attack]
            canAttack: true
            shoot_sound: laser
            [ai]
            ai_considerSameAsBuilding: true
            [action_fire]
            text: Launch
            """.trimIndent(),
        )
        assertEquals(UnitRenderFields.fingerprint(base), UnitRenderFields.fingerprint(edited))
    }

    @Test
    fun `visual and motion edits change the fingerprint`() {
        val base = parse(
            """
            [core]
            name: tank
            [graphics]
            image: tank.png
            imageScale: 0.8
            [movement]
            moveSpeed: 1
            """.trimIndent(),
        )
        val image = parse(
            """
            [core]
            name: tank
            [graphics]
            image: tank2.png
            imageScale: 0.8
            [movement]
            moveSpeed: 1
            """.trimIndent(),
        )
        val speed = parse(
            """
            [core]
            name: tank
            [graphics]
            image: tank.png
            imageScale: 0.8
            [movement]
            moveSpeed: 2
            """.trimIndent(),
        )
        assertNotEquals(UnitRenderFields.fingerprint(base), UnitRenderFields.fingerprint(image))
        assertNotEquals(UnitRenderFields.fingerprint(base), UnitRenderFields.fingerprint(speed))
    }

    @Test
    fun `turret order is part of the fingerprint`() {
        val first = parse(
            """
            [graphics]
            image: body.png
            [turret_1]
            x: 0
            [turret_2]
            x: 10
            """.trimIndent(),
        )
        val second = parse(
            """
            [graphics]
            image: body.png
            [turret_2]
            x: 10
            [turret_1]
            x: 0
            """.trimIndent(),
        )
        assertNotEquals(UnitRenderFields.fingerprint(first), UnitRenderFields.fingerprint(second))
    }

    @Test
    fun `sections are classified for the editor and report`() {
        assertEquals(RenderSectionKind.GRAPHICS, UnitRenderFields.sectionKind("graphics"))
        assertEquals(RenderSectionKind.TURRET, UnitRenderFields.sectionKind("turret_3"))
        assertEquals(RenderSectionKind.NON_RENDER, UnitRenderFields.sectionKind("action_build"))
        assertEquals(RenderSectionKind.UNKNOWN, UnitRenderFields.sectionKind("mystery"))
        assertTrue(UnitRenderFields.affectsRendering("graphics", "image"))
        assertTrue(UnitRenderFields.affectsRendering("graphics", "someNewGameField"))
        assertTrue(!UnitRenderFields.affectsRendering("graphics", "icon_build"))
        assertTrue(!UnitRenderFields.affectsRendering("attack", "shootDamageMultiplier"))
        assertTrue(UnitRenderFields.affectsRendering("movement", "moveSpeed"))
        assertTrue(UnitRenderFields.affectsRendering("turret_1", "idleSpin"))
    }

    @Test
    fun `render property count ignores gameplay sections`() {
        val document = parse(
            """
            [graphics]
            image: body.png
            icon_build: icon.png
            [attack]
            canAttack: true
            shootDamageMultiplier: 2
            [ai]
            ai_isHighPriority: true
            """.trimIndent(),
        )
        assertEquals(2, UnitRenderFields.renderPropertyCount(document))
        assertEquals(2, UnitRenderFields.renderSections(document).size)
    }

    private fun parse(ini: String): UnitDocument =
        when (val result = UnitsIniToJsonConverter.convert(ini)) {
            is ConversionResult.Success -> result.value.document
            is ConversionResult.Failure -> error("fixture does not parse: ${result.issues}")
        }
}
