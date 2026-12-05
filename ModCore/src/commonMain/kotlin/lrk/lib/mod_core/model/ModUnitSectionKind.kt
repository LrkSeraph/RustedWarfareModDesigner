package lrk.lib.mod_core.model

/**
 * Coarse classification derived from the raw section name.
 *
 * JSON IR stores only the raw name; this enum is a convenience for callers that
 * need to know whether a section is a singleton, a named repeatable section, a
 * comment, or unknown. Classification is case-sensitive and must not change the
 * stored name.
 */
enum class ModUnitSectionKind {
    CORE,
    CAN_BUILD,
    GRAPHICS,
    ATTACK,
    TURRET,
    PROJECTILE,
    MOVEMENT,
    AI,
    LEG,
    ARM,
    ATTACHMENT,
    ACTION,
    HIDDEN_ACTION,
    EFFECT,
    ANIMATION,
    PLACEMENT_RULE,
    GLOBAL_RESOURCE,
    RESOURCE,
    DECAL,
    COMMENT,
    TEMPLATE,
    UNKNOWN;

    val isSingleton: Boolean
        get() = this == CORE || this == GRAPHICS || this == ATTACK || this == MOVEMENT || this == AI

    val isRepeatable: Boolean
        get() = this in REPEATABLE_KINDS

    /** INI section name prefix for repeatable kinds, or the full name for singletons. */
    val namePrefix: String?
        get() = when (this) {
            CORE -> "core"
            CAN_BUILD -> "canBuild_"
            GRAPHICS -> "graphics"
            ATTACK -> "attack"
            TURRET -> "turret_"
            PROJECTILE -> "projectile_"
            MOVEMENT -> "movement"
            AI -> "ai"
            LEG -> "leg_"
            ARM -> "arm_"
            ATTACHMENT -> "attachment_"
            ACTION -> "action_"
            HIDDEN_ACTION -> "hiddenAction_"
            EFFECT -> "effect_"
            ANIMATION -> "animation_"
            PLACEMENT_RULE -> "placementRule_"
            GLOBAL_RESOURCE -> "global_resource_"
            RESOURCE -> "resource_"
            DECAL -> "decal_"
            COMMENT -> "comment_"
            TEMPLATE -> "template_"
            UNKNOWN -> null
        }

    /** User-facing INI section template, for example `[turret_%s]`. */
    val sectionNameTemplate: String?
        get() {
            val prefix = namePrefix ?: return null
            return if (isSingleton) "[$prefix]" else "[$prefix%s]"
        }

    /**
     * Builds a concrete section name. Singletons ignore [argument]; repeatable
     * kinds require a non-blank argument.
     */
    fun createName(argument: String = ""): String? {
        val prefix = namePrefix ?: return null
        return if (isSingleton) prefix else "$prefix${argument.trim()}"
    }

    companion object {
        private val REPEATABLE_KINDS = setOf(
            CAN_BUILD, TURRET, PROJECTILE, LEG, ARM, ATTACHMENT, ACTION, HIDDEN_ACTION,
            EFFECT, ANIMATION, PLACEMENT_RULE, GLOBAL_RESOURCE, RESOURCE, DECAL, COMMENT, TEMPLATE
        )

        private val PREFIXES: List<Pair<String, ModUnitSectionKind>> = listOf(
            // comment_ must be checked before action_ and friends.
            "comment_" to COMMENT,
            "canBuild_" to CAN_BUILD,
            "turret_" to TURRET,
            "projectile_" to PROJECTILE,
            "leg_" to LEG,
            "arm_" to ARM,
            "attachment_" to ATTACHMENT,
            "hiddenAction_" to HIDDEN_ACTION,
            "action_" to ACTION,
            "effect_" to EFFECT,
            "animation_" to ANIMATION,
            "placementRule_" to PLACEMENT_RULE,
            "global_resource_" to GLOBAL_RESOURCE,
            "resource_" to RESOURCE,
            "decal_" to DECAL,
            "template_" to TEMPLATE
        )

        fun classify(sectionName: String): ModUnitSectionKind {
            when (sectionName) {
                "core" -> return CORE
                "graphics" -> return GRAPHICS
                "attack" -> return ATTACK
                "movement" -> return MOVEMENT
                "ai" -> return AI
            }
            PREFIXES.forEach { (prefix, kind) ->
                if (sectionName.startsWith(prefix)) return kind
            }
            return UNKNOWN
        }
    }
}
