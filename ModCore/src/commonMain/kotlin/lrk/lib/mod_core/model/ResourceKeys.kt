package lrk.lib.mod_core.model

/**
 * Key patterns for properties whose value points at an image or audio asset.
 *
 * The importer and the editor linter must agree on these names; keeping them in
 * commonMain makes that contract explicit. Matching is intentionally broad:
 * unknown keys are only treated as resources when the name clearly says so.
 */
object ResourceKeys {
    private val IMAGE_KEYS = setOf(
        "image",
        "image_back",
        "image_shield",
        "image_wreak",
        "image_turret",
        "image_leg",
        "image_foot",
        "image_end",
        "image_shadow",
        "imageShadow",
        "image_end_shadow",
        "image_foot_shadow",
        "image_middle",
        "iconImage",
        "iconExtraImage",
        "icon_zoomed_out",
        "icon_build",
        "chargeEffectImage",
        "beamImage",
        "beamImageStart",
        "beamImageEnd",
        "beamImageStartRotated",
        "beamImageEndRotated",
    )

    private val AUDIO_KEYS = setOf(
        "shoot_sound",
        "soundOnAttackOrder",
        "soundOnMoveOrder",
        "soundOnNewSelection",
        "soundOnDeath",
        "playSoundAtUnit",
        "playSoundGlobally",
        "playSoundToPlayer",
        "playSoundToPlayerOnQueue",
        "alsoPlaySound",
    )

    fun isImageKey(key: String): Boolean {
        return key in IMAGE_KEYS || key.startsWith("image_") || key.endsWith("Image") ||
            (key.startsWith("icon") && key.endsWith("Image"))
    }

    fun isAudioKey(key: String): Boolean {
        return key in AUDIO_KEYS || key.startsWith("soundOn") || key.startsWith("playSound")
    }
}
