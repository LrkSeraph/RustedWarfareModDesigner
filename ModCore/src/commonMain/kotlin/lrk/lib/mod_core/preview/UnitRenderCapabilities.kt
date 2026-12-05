package lrk.lib.mod_core.preview

import lrk.lib.mod_core.model.UnitDocument

/**
 * High-level answer to "what can the preview show for this unit?".
 *
 * This is deliberately independent of images and Compose: the editor uses it to
 * decide which preview controls are useful, and `unitVisualReport` prints the
 * same data for a single unit or a whole directory.
 */
data class UnitRenderCapabilities(
    val renderable: Boolean,
    val issues: List<String>,
    val bodyImage: String?,
    val bodyFrameCount: Int,
    val hasShadow: Boolean,
    val hasWreck: Boolean,
    val hasShield: Boolean,
    val turretCount: Int,
    val visibleTurretCount: Int,
    val turretImages: List<String>,
    val armCount: Int,
    val legCount: Int,
    val spinners: Int,
    val movable: Boolean,
    val movementType: String?,
    val verticalDrift: Float,
    val canAttack: Boolean,
    val projectileCount: Int,
    val idleAnimation: Boolean,
    val movingAnimation: Boolean,
    val attackAnimation: Boolean,
    val effectTriggers: Set<UnitEffectTrigger>,
    val effects: List<UnitEffectInfo>,
    /** Hash of the fields that can change the preview; see [UnitRenderFields]. */
    val renderFingerprint: String = "",
    val renderPropertyCount: Int = 0,
) {
    val hasAnimation: Boolean
        get() = idleAnimation || movingAnimation || attackAnimation

    val animatedBody: Boolean
        get() = bodyFrameCount > 1

    /** Stable, human-readable summary used by the CLI. */
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (!renderable) {
            parts += "not renderable"
        } else {
            parts += "body"
            if (bodyFrameCount > 1) parts += "frames=$bodyFrameCount"
            if (hasShadow) parts += "shadow"
            if (hasWreck) parts += "wreck"
            if (hasShield) parts += "shield"
            if (visibleTurretCount > 0) parts += "turrets=$visibleTurretCount"
            if (spinners > 0) parts += "spinners=$spinners"
            if (movable) parts += "move=${movementType ?: "yes"}"
            if (verticalDrift > 0f) parts += "bob=$verticalDrift"
            if (canAttack) parts += "attack"
            if (attackAnimation) parts += "attack-anim"
            if (effectTriggers.isNotEmpty()) {
                parts += "fx=" + effectTriggers.sortedBy { it.name }.joinToString(",") { it.key }
            }
        }
        return parts.joinToString(" · ")
    }

    fun reportLines(): List<String> = buildList {
        add("renderable: $renderable")
        add("body: ${bodyImage ?: "-"}")
        add("frames: $bodyFrameCount${if (hasShadow) ", shadow" else ""}${if (hasWreck) ", wreck" else ""}${if (hasShield) ", shield" else ""}")
        add("turrets: $turretCount ($visibleTurretCount visible)")
        if (turretImages.isNotEmpty()) add("turret images: ${turretImages.joinToString(", ")}")
        add("parts: arms=$armCount legs=$legCount spinners=$spinners")
        add("movement: ${if (movable) movementType ?: "yes" else "none"}")
        if (verticalDrift > 0f) add("vertical drift: $verticalDrift")
        add("attack: $canAttack, projectiles=$projectileCount")
        add("animations: idle=$idleAnimation moving=$movingAnimation attack=$attackAnimation")
        add("effects: ${if (effects.isEmpty()) "-" else effects.joinToString(", ") { it.name }}")
        add("render fields: $renderPropertyCount, fingerprint=$renderFingerprint")
        add("triggers: ${if (effectTriggers.isEmpty()) "-" else effectTriggers.sortedBy { it.name }.joinToString(", ") { it.key }}")
        if (issues.isNotEmpty()) add("issues: ${issues.joinToString("; ")}")
    }

    companion object {
        val EMPTY = UnitRenderCapabilities(
            renderable = false,
            issues = listOf("no unit document"),
            bodyImage = null,
            bodyFrameCount = 0,
            hasShadow = false,
            hasWreck = false,
            hasShield = false,
            turretCount = 0,
            visibleTurretCount = 0,
            turretImages = emptyList(),
            armCount = 0,
            legCount = 0,
            spinners = 0,
            movable = false,
            movementType = null,
            verticalDrift = 0f,
            canAttack = false,
            projectileCount = 0,
            idleAnimation = false,
            movingAnimation = false,
            attackAnimation = false,
            effectTriggers = emptySet(),
            effects = emptyList(),
            renderFingerprint = "",
            renderPropertyCount = 0,
        )
    }
}

enum class UnitEffectTrigger(val key: String) {
    MUZZLE("muzzle"),
    IMPACT("impact"),
    DEATH("death"),
    MOVEMENT("movement"),
    TRAIL("trail"),
    CHARGE("charge"),
    CUSTOM("custom"),
}

data class UnitEffectInfo(
    val name: String,
    val source: String,
    val triggers: Set<UnitEffectTrigger>,
)

object UnitRenderInspector {
    private val effectKeys = mapOf(
        "shoot_flame" to UnitEffectTrigger.MUZZLE,
        "shoot_light" to UnitEffectTrigger.MUZZLE,
        "explodeEffect" to UnitEffectTrigger.IMPACT,
        "explodeEffectOnShield" to UnitEffectTrigger.IMPACT,
        "effectOnDeath" to UnitEffectTrigger.DEATH,
        "effectOnDeathGroundCollosion" to UnitEffectTrigger.DEATH,
        "dustEffect" to UnitEffectTrigger.MOVEMENT,
        "movementEffect" to UnitEffectTrigger.MOVEMENT,
        "trailEffect" to UnitEffectTrigger.TRAIL,
        "chargeEffectImage" to UnitEffectTrigger.CHARGE,
    )

    fun inspect(document: UnitDocument): UnitRenderCapabilities {
        val graphics = document.section("graphics")
        val attack = document.section("attack")
        val movement = document.section("movement")

        val issues = mutableListOf<String>()
        if (document.sections.isEmpty()) {
            issues += "unit has no sections"
        }
        if (graphics == null) {
            issues += "missing [graphics] section"
        }
        val bodyImage = graphics?.string("image")?.takeUnless { it.isNone() }
        if (bodyImage == null) {
            issues += "[graphics] image is missing or NONE"
        }
        val totalFrames = graphics?.int("total_frames") ?: 1
        if (bodyImage != null && totalFrames <= 0) {
            issues += "total_frames must be positive"
        }

        val turretSections = document.sections.filter { it.name.startsWith("turret_") }
        val defaultTurretImage = graphics?.string("image_turret")?.takeUnless { it.isNone() }
        val turretImages = turretSections.mapNotNull { section ->
            section.string("image")?.takeUnless { it.isNone() } ?: defaultTurretImage
        }
        val visibleTurrets = turretSections.count { section ->
            val ownImage = section.string("image")
            val hasImage = when {
                ownImage == null -> defaultTurretImage != null
                ownImage.isNone() -> false
                else -> true
            }
            hasImage && section.bool("invisible") != true
        }

        val arms = document.sections.count { it.name.startsWith("arm_") }
        val legs = document.sections.count { it.name.startsWith("leg_") }
        val spinners = document.sections.count { section ->
            (section.name.startsWith("arm_") || section.name.startsWith("leg_")) &&
                section.string("image_end")?.isNone() == false
        }

        val canAttack = attack?.boolean("canAttack") ?: false
        val projectiles = document.sections.count { it.name.startsWith("projectile_") }
        val attackAnimation = hasAnimation(document, "attack")
        val movingAnimation = hasAnimation(document, "moving")
        val idleAnimation = hasAnimation(document, "idle")

        val effectTriggers = linkedSetOf<UnitEffectTrigger>()
        val effects = linkedMapOf<String, MutableEffect>()

        effectKeys.forEach { (key, trigger) ->
            val values = document.sections.flatMap { it.values(key) }
                .flatMap { it.split(',') }
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("false", true) && !it.equals("true", true) }
            if (values.isNotEmpty() || key == "shoot_light" && document.sections.any { it.string("shoot_light") != null }) {
                effectTriggers += trigger
            }
            values.forEach { raw ->
                val name = raw.removeSuffix("*3").removeSuffix("*2").trim()
                if (name.isEmpty()) return@forEach
                if (key == "shoot_light") return@forEach
                if (name.equals("true", true) || name.equals("false", true)) return@forEach
                val effect = effects.getOrPut(name) { MutableEffect(name, "trigger: $key") }
                effect.triggers += trigger
            }
        }
        if (document.sections.any { it.string("dustEffect")?.equals("true", true) == true }) {
            effects.getOrPut("dust") { MutableEffect("dust", "trigger: dustEffect") }
                .triggers += UnitEffectTrigger.MOVEMENT
            effectTriggers += UnitEffectTrigger.MOVEMENT
        }

        document.sections
            .filter { it.name.startsWith("effect_") }
            .forEach { section ->
                val name = section.name.removePrefix("effect_")
                if (name.isEmpty()) return@forEach
                effects.getOrPut(name) { MutableEffect(name, "section: [${section.name}]") }
                    .triggers += UnitEffectTrigger.CUSTOM
                effectTriggers += UnitEffectTrigger.CUSTOM
            }

        val movementType = movement?.string("movementType")?.trim()?.takeUnless { it.isEmpty() || it.isNone() }
        val canMoveFlag = movement?.bool("canMove")
        val movable = canMoveFlag != false && movement != null &&
            (movementType != null || (movement.double("moveSpeed") ?: 0.0) > 0.0)

        return UnitRenderCapabilities(
            renderable = bodyImage != null && totalFrames > 0,
            issues = issues,
            bodyImage = bodyImage,
            bodyFrameCount = if (bodyImage != null) totalFrames.coerceAtLeast(0) else 0,
            hasShadow = graphics?.string("image_shadow")?.takeUnless { it.isNone() } != null,
            hasWreck = graphics?.string("image_wreak")?.isNone() == false,
            hasShield = graphics?.string("image_shield")?.isNone() == false,
            turretCount = turretSections.size,
            visibleTurretCount = visibleTurrets,
            turretImages = turretImages,
            armCount = arms,
            legCount = legs,
            spinners = spinners,
            movable = movable,
            movementType = movementType,
            verticalDrift = movement?.double("targetHeightDrift")?.toFloat() ?: 0f,
            canAttack = canAttack,
            projectileCount = projectiles,
            idleAnimation = idleAnimation,
            movingAnimation = movingAnimation,
            attackAnimation = attackAnimation,
            effectTriggers = effectTriggers,
            effects = effects.values.map { it.toInfo() },
            renderFingerprint = UnitRenderFields.fingerprint(document),
            renderPropertyCount = UnitRenderFields.renderPropertyCount(document),
        )
    }

    private fun hasAnimation(document: UnitDocument, name: String): Boolean {
        if (document.section("animation_$name") != null) return true
        return document.section("graphics")?.string("animation_${name}_start") != null
    }

    private class MutableEffect(val name: String, val source: String) {
        val triggers = linkedSetOf<UnitEffectTrigger>()
        fun toInfo() = UnitEffectInfo(name, source, triggers.toSet())
    }
}

internal fun String.isNone(): Boolean = trim().equals("NONE", ignoreCase = true)

internal fun lrk.lib.mod_core.model.UnitSection.string(key: String): String? =
    property(key)?.value?.trim()?.takeIf { it.isNotEmpty() }

internal fun lrk.lib.mod_core.model.UnitSection.bool(key: String): Boolean? =
    string(key)?.let { value ->
        when (value.lowercase()) {
            "true", "yes", "1" -> true
            "false", "no", "0" -> false
            else -> null
        }
    }

internal fun lrk.lib.mod_core.model.UnitSection.boolean(key: String): Boolean =
    bool(key) == true

internal fun lrk.lib.mod_core.model.UnitSection.int(key: String): Int? =
    string(key)?.let { value -> value.substringBefore(' ').toIntOrNull() }

internal fun lrk.lib.mod_core.model.UnitSection.double(key: String): Double? =
    string(key)?.let { value -> value.substringBefore(' ').toDoubleOrNull() }
