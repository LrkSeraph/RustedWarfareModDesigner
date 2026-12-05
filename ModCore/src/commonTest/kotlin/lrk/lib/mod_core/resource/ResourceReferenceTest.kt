package lrk.lib.mod_core.resource

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResourceReferenceTest {
    @Test
    fun `parses the four engine anchors`() {
        assertEquals(
            ResourceReference(ResourceNamespace.RELATIVE, "body.png"),
            ResourceReferenceParser.parse("body.png"),
        )
        assertEquals(
            ResourceReference(ResourceNamespace.ROOT, "images/body.png"),
            ResourceReferenceParser.parse("ROOT:images/body.png"),
        )
        assertEquals(
            ResourceReference(ResourceNamespace.SHARED, "glow.png"),
            ResourceReferenceParser.parse("SHARED:glow.png"),
        )
        assertEquals(
            ResourceReference(ResourceNamespace.CORE, "turrets/top.png"),
            ResourceReferenceParser.parse("CORE:turrets/top.png"),
        )
    }

    @Test
    fun `shadow is a wrapper around the real anchor`() {
        assertEquals(
            ResourceReference(ResourceNamespace.ROOT, "images/body.png"),
            ResourceReferenceParser.parse("SHADOW:ROOT:images/body.png"),
        )
    }

    @Test
    fun `normalizes separators and quotes`() {
        assertEquals(
            ResourceReference(ResourceNamespace.ROOT, "images/body.png"),
            ResourceReferenceParser.parse("\"ROOT:images\\body.png\""),
        )
    }

    @Test
    fun `skips engine namespaces and keywords`() {
        listOf(
            "NONE",
            "AUTO",
            "AUTO_ANIMATED",
            "AUTO:body.png",
            "CUSTOM:dustL",
            "SHADOW:",
            "SHADOW:NONE",
        ).forEach { assertNull(ResourceReferenceParser.parse(it), it) }
    }

    @Test
    fun `rejects absolute and escaping paths`() {
        listOf(
            "/images/body.png",
            "ROOT:/images/body.png",
            "C:\\images\\body.png",
            "ROOT:../body.png",
            "images/../../body.png",
        ).forEach { assertNull(ResourceReferenceParser.parse(it), it) }
    }
}
