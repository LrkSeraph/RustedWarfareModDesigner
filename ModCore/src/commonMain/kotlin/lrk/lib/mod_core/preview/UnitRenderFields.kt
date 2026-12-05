package lrk.lib.mod_core.preview

import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitSection

/**
 * How a unit section participates in the preview.
 *
 * The editor keeps the whole ini document because every field must round-trip,
 * but only a small part of it changes the pixels. Keeping that split explicit
 * has two benefits:
 *
 *  - the preview can skip rebuilding its scene while the user edits economy,
 *    AI, action or sound fields;
 *  - the renderer model has one documented place to look for "did I miss a
 *    graphics field?".
 */
enum class RenderSectionKind {
    CORE,
    GRAPHICS,
    ATTACK,
    MOVEMENT,
    TURRET,
    PROJECTILE,
    PART,
    EFFECT,
    ANIMATION,
    DECAL,
    NON_RENDER,
    UNKNOWN,
}

/** What a field can change in the preview. */
enum class RenderFieldImpact {
    /** Image, colour, layer, visibility or another direct pixel change. */
    VISUAL,

    /** Mount position, size, attachment or another geometry change. */
    LAYOUT,

    /** Speed, turn rate, recoil, idle motion or another animated change. */
    MOTION,

    /** No effect on the preview. */
    NONE,
}

/**
 * Field-level filter between the editable ini document and the render model.
 *
 * The reference lists far more keys than the preview can draw: damage, AI,
 * sounds, energy, build queues, actions and tags do not change the sprite. The
 * lists below are deliberately conservative for `[graphics]`, `[turret_*]`,
 * `[projectile_*]`, `[effect_*]` and the animation/decal sections: unknown keys
 * in those sections are treated as visual so a new game field still triggers a
 * rebuild. Sections that only contain gameplay data are skipped completely.
 *
 * The catalog mirrors `docs/Mod/RustedWarfareModdingReference.yaml`; see
 * `docs/design/ModCore/RenderFields.md` for the human-readable table.
 */
object UnitRenderFields {
    fun sectionKind(rawName: String): RenderSectionKind {
        val name = rawName.trim().lowercase()
        return when {
            name == "core" -> RenderSectionKind.CORE
            name == "graphics" -> RenderSectionKind.GRAPHICS
            name == "attack" -> RenderSectionKind.ATTACK
            name == "movement" -> RenderSectionKind.MOVEMENT
            name.startsWith("turret_") -> RenderSectionKind.TURRET
            name.startsWith("projectile_") -> RenderSectionKind.PROJECTILE
            name.startsWith("arm_") || name.startsWith("leg_") -> RenderSectionKind.PART
            name.startsWith("effect_") -> RenderSectionKind.EFFECT
            name.startsWith("animation_") -> RenderSectionKind.ANIMATION
            name.startsWith("decal_") -> RenderSectionKind.DECAL
            name.startsWith("canbuild_") ||
                name.startsWith("action_") ||
                name.startsWith("hiddenaction_") ||
                name.startsWith("attachment_") ||
                name.startsWith("placementrule_") ||
                name.startsWith("resource_") ||
                name.startsWith("comment_") ||
                name == "ai" -> RenderSectionKind.NON_RENDER
            else -> RenderSectionKind.UNKNOWN
        }
    }

    fun impact(sectionName: String, key: String): RenderFieldImpact {
        val kind = sectionKind(sectionName)
        val field = key.trim().lowercase()
        return when (kind) {
            RenderSectionKind.CORE -> when (field) {
                "name", "globalscale", "copyfrom" -> RenderFieldImpact.VISUAL
                "radius", "displayradius", "shieldrenderradius" -> RenderFieldImpact.LAYOUT
                else -> RenderFieldImpact.NONE
            }

            RenderSectionKind.GRAPHICS -> when {
                field in GRAPHICS_NONE -> RenderFieldImpact.NONE
                field.startsWith("movementeffect") ||
                    field == "dusteffect" ||
                    field.startsWith("dusteffect") ||
                    field.startsWith("splasteffect") ||
                    field.startsWith("repaireffect") ||
                    field.startsWith("reclaimeffect") -> RenderFieldImpact.MOTION
                else -> RenderFieldImpact.VISUAL
            }

            RenderSectionKind.ATTACK -> when (field) {
                "canattack", "maxattackrange", "shootdelay", "turretsize",
                "turretturnspeed", "turretrotatewithbody", "isfixedfiring",
                "ismelee", "meleeengangementdistance", "attackmovement",
                "aimoffsetspread" -> RenderFieldImpact.MOTION
                "canattacklandunits", "canattackflyingunits",
                "canattackunderwaterunits", "canattacknottouchingwaterunits",
                "canattackcondition", "canonlyattackunitswithtags",
                "canonlyattackunitswithouttags", "turretmultitargeting",
                "stoptargetingafterfiring", "disablepassivetargeting" -> RenderFieldImpact.MOTION
                else -> RenderFieldImpact.NONE
            }

            RenderSectionKind.MOVEMENT ->
                if (field in MOVEMENT_NONE) RenderFieldImpact.NONE else RenderFieldImpact.MOTION

            RenderSectionKind.TURRET -> when {
                field in TURRET_NONE -> RenderFieldImpact.NONE
                field == "x" || field == "y" || field == "height" ||
                    field == "barrelx" || field == "barrely" ||
                    field == "barrelheight" || field == "size" ||
                    field == "yaxisscaling" || field == "attachedto" -> RenderFieldImpact.LAYOUT
                field == "projectile" || field == "altprojectile" ||
                    field == "image" || field == "image_applyteamcolors" ||
                    field == "image_drawoffsetx" || field == "image_drawoffsety" ||
                    field == "chargeeffectimage" || field == "shoot_flame" ||
                    field == "shoot_light" || field == "copyfrom" ||
                    field == "slave" -> RenderFieldImpact.VISUAL
                else -> RenderFieldImpact.MOTION
            }

            RenderSectionKind.PROJECTILE -> when {
                field in PROJECTILE_NONE -> RenderFieldImpact.NONE
                field == "frame" || field == "drawsize" || field == "drawtype" ||
                    field == "image" || field == "color" ||
                    field == "teamcolorratio" || field == "teamcolorratio_sourceratio" ||
                    field == "explodeeffect" || field == "explodeeffectonshield" ||
                    field == "effectoncreate" || field == "traileffect" ||
                    field == "lasereffect" || field == "lightingeffect" ||
                    field == "lightcolor" || field == "lightsize" ||
                    field == "lightcastonground" || field == "beamimage" ||
                    field == "beamimageoffsetrate" || field == "beamimagestart" ||
                    field == "beamimageend" || field == "beamimagestartrotated" ||
                    field == "beamimageendrotated" || field == "instant" ||
                    field == "invisible" || field == "drawunderunits" -> RenderFieldImpact.VISUAL
                else -> RenderFieldImpact.MOTION
            }

            RenderSectionKind.PART ->
                if (field in PART_NONE) RenderFieldImpact.NONE else RenderFieldImpact.VISUAL

            RenderSectionKind.EFFECT ->
                if (field in EFFECT_NONE) RenderFieldImpact.NONE else RenderFieldImpact.VISUAL

            RenderSectionKind.ANIMATION -> RenderFieldImpact.VISUAL

            RenderSectionKind.DECAL ->
                if (field in DECAL_NONE) RenderFieldImpact.NONE else RenderFieldImpact.VISUAL

            RenderSectionKind.NON_RENDER, RenderSectionKind.UNKNOWN -> RenderFieldImpact.NONE
        }
    }

    fun affectsRendering(sectionName: String, key: String): Boolean =
        impact(sectionName, key) != RenderFieldImpact.NONE

    /** Sections that the preview reads at all, in document order. */
    fun renderSections(document: UnitDocument): List<UnitSection> =
        document.sections.filter { sectionKind(it.name) != RenderSectionKind.NON_RENDER &&
            sectionKind(it.name) != RenderSectionKind.UNKNOWN }

    fun renderPropertyCount(document: UnitDocument): Int =
        document.sections.sumOf { section ->
            val kind = sectionKind(section.name)
            if (kind == RenderSectionKind.NON_RENDER || kind == RenderSectionKind.UNKNOWN) {
                0
            } else {
                section.properties.count { affectsRendering(section.name, it.key) }
            }
        }

    /**
     * Stable hash of every field that can change the preview.
     *
     * Section and property order are part of the hash: turrets are painted in
     * ini order and duplicate keys are legal. Node ids and `extras` are ignored,
     * so an edit that only changes ids or non-render fields keeps the same
     * fingerprint. The result is used by the editor to skip scene rebuilds and
     * by the repository as a cache key.
     */
    fun fingerprint(document: UnitDocument): String {
        var hash = FNV_OFFSET
        fun feed(value: String) {
            for (byte in value.encodeToByteArray()) {
                hash = hash xor (byte.toLong() and 0xffL)
                hash *= FNV_PRIME
            }
            // A separator prevents ["ab","c"] and ["a","bc"] hashing alike.
            hash = hash xor 0x1fL
            hash *= FNV_PRIME
        }

        for (section in document.sections) {
            val kind = sectionKind(section.name)
            if (kind == RenderSectionKind.NON_RENDER || kind == RenderSectionKind.UNKNOWN) continue
            feed("[" + section.name + "]")
            for (property in section.properties) {
                if (impact(section.name, property.key) == RenderFieldImpact.NONE) continue
                feed(property.key)
                feed(property.value.trim())
            }
            feed(";")
        }
        return hash.toULong().toString(16).padStart(16, '0')
    }

    private val GRAPHICS_NONE = setOf(
        "icon_build",
        "icon_zoomed_out",
        "icon_zoomed_out_nevershow",
        "showtransportbar",
        "showhealthbar",
        "showenergybar",
        "showshieldbar",
        "showqueuebar",
        "showshotdelaybar",
        "showselectionindicator",
        "showrangeuiguide",
        "isvisibletoenemies",
        "whenbeingbuiltmaketransparenttill",
        "disablelowhpfire",
        "disablelowhpsmoke",
        "displaylocalekey",
        "displaytext",
        "displaydescription",
    )

    private val MOVEMENT_NONE = setOf(
        "joinsgroupformations",
        "ignoremoveorders",
    )

    private val TURRET_NONE = setOf(
        "shoot_sound",
        "shoot_sound_vol",
        "energyusage",
        "resourceusage",
        "laserdefenceenergyuse",
        "interceptprojectiles_withtags",
        "interceptprojectiles_andtargetinggroundunderdistance",
        "interceptprojectiles_andunderdistance",
        "interceptprojectiles_andoverheight",
        "canonlyattackunitswithtags",
        "canonlyattackunitswithouttags",
        "unloaduptoxunitsandgiveattackorder",
        "onshoot_triggeractions",
        "showrangeuiguide",
        "warmupcalldownrate",
        "warmupnoreset",
        "warmupshootdelaytransfer",
        "barreloffsetx_onoddshots",
        "onShoot_playAnimation".lowercase(),
    )

    private val PROJECTILE_NONE = setOf(
        "directdamage",
        "areadamage",
        "arearadius",
        "areadamagenofalloff",
        "arearadiusfromedge",
        "areaexpandtime",
        "areahitairandlandatsametime",
        "areahitunderwateralways",
        "areaignoreunitscloserthan",
        "deflectionpower",
        "buildingdamagemultiplier",
        "shielddamagemultiplier",
        "shielddefectionmultiplier",
        "hulldamagemultiplier",
        "ignoreparentshootdamagemultiplier",
        "armourignoreamount",
        "friendlyfire",
        "hitsound",
        "shouldrevealfog",
        "nukeweapon",
        "tags",
        "unloaduptoxunitsfromsource",
        "teleportsource",
        "spawnunit",
        "spawnprojectilesonendoflife",
        "spawnprojectilesonexplode",
        "spawnprojectilesoncreate",
        "converthittosourceteam",
        "interceptprojectile_removetargetlifeonly",
        "retargetinginflight",
        "retargetinginflightsearchdelay",
        "retargetinginflightsearchrange",
        "retargetinginflightsearchlead",
        "retargetinginflightsearchonlytags",
        "autotargetingondeadtarget",
        "autotargetingondeadtargetrange",
        "autotargetingondeadtargetlead",
        "disableleadtargeting",
        "leadtargetingspeedcalculation",
        "pushforce",
        "pushvelocity",
        "alwaysvisibleinfog",
        "mutatorx_ifunitwithtags",
        "mutatorx_ifunitwithouttags",
        "delayedstarttimer",
    )

    private val PART_NONE = setOf(
        "drawlegwhenzoomedout",
        "drawfootwhenzoomedout",
    )

    private val EFFECT_NONE = setOf(
        "alsoplaysound",
        "showinfog",
        "createwhenoffscreen",
        "createwhenzoomedout",
        "priority",
        "spawnchance",
    )

    private val DECAL_NONE = setOf(
        "onlywhenselectedbyownplayer",
        "onlywhenselectedbyenemyplayer",
        "onlywhenselectedbyallynotownplayer",
        "onlywhenselectedbyanyplayer",
        "includeparentsselection",
        "onlyteam",
        "onlywhileactive",
        "onlywhilealive",
        "onlyinpreview",
        "onlywithzoomlevelormore",
        "onlyonnonpreview",
        "onlyplayerswithunitcontrol",
        "onlyonbodyframeof",
        "onlyinblueprint",
        "onlyonnonblueprint",
    )

    private const val FNV_OFFSET = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    private const val FNV_PRIME = 0x100000001b3L
}
