package lrk.lib.mod_core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TargetVersionTest {
    @Test
    fun `only mainline targets are exposed`() {
        assertEquals(
            listOf("1.13", "1.14", "1.15", "1.16"),
            TargetVersion.entries.map { it.label },
        )
    }

    @Test
    fun `patch versions map to their mainline target`() {
        assertEquals(TargetVersion.V1_13, TargetVersion.from(ModVersion.V_1_13_3))
        assertEquals(TargetVersion.V1_14, TargetVersion.from(ModVersion.V_1_14_P6))
        assertEquals(TargetVersion.V1_15, TargetVersion.from(ModVersion.V_1_15_P9))
        assertEquals(TargetVersion.V1_15, TargetVersion.from(ModVersion.V_1_15_P11))
        assertEquals(TargetVersion.V1_16, TargetVersion.from(ModVersion.All))
    }

    @Test
    fun `patch numbers do not invalidate a property on the same line`() {
        assertTrue(TargetVersion.V1_15.supports("1.15p9"))
        assertTrue(TargetVersion.V1_15.supports("1.15.11"))
        assertTrue(TargetVersion.V1_16.supports("1.13.3"))
        assertFalse(TargetVersion.V1_14.supports("1.15p9"))
        assertFalse(TargetVersion.V1_13.supports("1.14"))
    }

    @Test
    fun `dependency fields require 1_16`() {
        assertFalse(TargetVersion.V1_15.supportsDependencies)
        assertTrue(TargetVersion.V1_16.supportsDependencies)
    }
}
