package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.graphics.ImageBitmap
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitSection
import lrk.lib.mod_core.preview.UnitRenderCapabilities
import lrk.lib.mod_core.preview.UnitRenderFields
import lrk.lib.mod_core.preview.UnitRenderInspector
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class VisualTexture(
    val path: String,
    val bitmap: ImageBitmap,
) {
    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height
}

/** Loads a texture by the raw ini value; implemented by [UnitAssetStore]. */
interface VisualAssetReader {
    fun loadImage(raw: String, unitPath: ProjectPath): VisualTexture?
    fun loadKitImage(path: String): VisualTexture?
}

data class Sprite(
    val texture: VisualTexture,
    val frameWidth: Int,
    val frameHeight: Int,
    val frames: Int,
) {
    fun frame(index: Int): Int {
        if (frames <= 1) return 0
        return ((index % frames) + frames) % frames
    }
}

data class EffectLibrary(
    val light: Sprite?,
    val flame: Sprite?,
    val explosion: Sprite?,
    val dust: Sprite?,
    val smoke: Sprite?,
    val shockwave: Sprite?,
    val projectile: Sprite?,
) {
    companion object {
        val EMPTY = EffectLibrary(null, null, null, null, null, null, null)
    }
}

data class AnimationSample(
    val frame: Int,
    val scale: Float,
)

data class AnimationSpec(
    val name: String,
    val start: Int,
    val end: Int,
    val speed: Float,
    val pingPong: Boolean,
    val scaleStart: Float = 1f,
    val scaleEnd: Float = 1f,
    /** `[animation_*] onActions` values, lower-case; empty for legacy graphics keys. */
    val actions: Set<String> = emptySet(),
) {
    val frameSpan: Int
        get() = max(1, end - start + 1)

    val cycleSeconds: Float
        get() = frameSpan * max(0.01f, speed) / 60f

    fun sample(timeSeconds: Float, defaultFrame: Int): AnimationSample {
        if (end < start) return AnimationSample(defaultFrame, 1f)
        val ticks = timeSeconds * 60f
        val step = max(0.01f, speed)
        val raw = ticks / step
        val span = frameSpan
        val frame = if (pingPong && span > 1) {
            val backAndForth = span * 2 - 2
            val value = (raw % backAndForth + backAndForth) % backAndForth
            start + (if (value <= span - 1) value else backAndForth - value).toInt()
        } else {
            start + (raw.toInt() % span)
        }
        val cycle = max(0.001f, cycleSeconds)
        val phase = ((timeSeconds % cycle) + cycle) % cycle / cycle
        val ease = if (pingPong) {
            if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
        } else {
            phase
        }
        val scale = scaleStart + (scaleEnd - scaleStart) * ease
        return AnimationSample(frame.coerceIn(start, end), scale)
    }
}

data class TurretVisual(
    val index: Int,
    val name: String,
    val x: Float,
    val y: Float,
    val height: Float,
    val yAxisScaling: Float,
    val barrelY: Float,
    val barrelX: Float,
    val drawOffsetX: Float,
    val drawOffsetY: Float,
    val recoilOffset: Float,
    val recoilOutTime: Float,
    val recoilReturnTime: Float,
    val turnSpeed: Float,
    val idleDir: Float,
    val image: VisualTexture?,
    val invisible: Boolean,
    val applyTeamColors: Boolean,
    val attachedTo: Int?,
    val projectileKey: String?,
    val shootFlame: String?,
    val shootLightColor: Int?,
    val canShoot: Boolean,
    val canAttackLand: Boolean,
    val canAttackAir: Boolean,
    val canAttackUnderwater: Boolean,
    val idleSpin: Float = 0f,
    val idleSweepAngle: Float = 0f,
    val idleSweepSpeed: Float = 0f,
    val idleSweepDelay: Float = 0f,
    val chargeImage: VisualTexture? = null,
    val warmupTicks: Float = 0f,
) {
    fun canAttack(kind: AttackTargetKind): Boolean = canShoot && when (kind) {
        AttackTargetKind.LAND -> canAttackLand
        AttackTargetKind.AIR -> canAttackAir
        AttackTargetKind.UNDERWATER -> canAttackUnderwater
    }
}

enum class AttackTargetKind {
    LAND,
    AIR,
    UNDERWATER,
}

data class PartVisual(
    val name: String,
    val isArm: Boolean,
    val x: Float,
    val y: Float,
    val image: VisualTexture?,
    val endDirOffset: Float,
    val spinRate: Float,
    val drawOverBody: Boolean,
    val alpha: Float,
    val applyTeamColors: Boolean,
    val hidden: Boolean,
)

data class ProjectileVisual(
    val index: Int,
    val frame: Int,
    val speed: Float,
    val life: Float,
    val drawSize: Float,
    val explodeEffect: String?,
    val trailEffect: String?,
    val instant: Boolean,
    val laserEffect: Boolean,
    val color: Int?,
)

/**
 * Whether an air/hover unit sits on the ground while idle.
 *
 * `landOnGround: true` and `landOnGround: onlyIdle` both mean "take off when
 * moving, settle back down when idle" in the kit units (bomber, bug_fly).
 * `false` (the default) keeps the unit airborne in every preview mode.
 */
enum class GroundingMode {
    NEVER,
    ON_IDLE,
    ;

    val landsWhenIdle: Boolean get() = this == ON_IDLE
}

data class UnitVisual(
    val name: String,
    val unitPath: ProjectPath,
    val body: VisualTexture,
    val back: VisualTexture?,
    val shadow: VisualTexture?,
    val wreak: VisualTexture?,
    val shield: VisualTexture?,
    val frameWidth: Int,
    val frameHeight: Int,
    val columns: Int,
    val totalFrames: Int,
    val defaultFrame: Int,
    val bodyScale: Float,
    val turretScale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val offsetHeight: Float,
    val globalScale: Float,
    val teamMode: TeamColorMode,
    val rotateWithDirection: Boolean,
    val lockBodyRotation: Boolean,
    val lockShadowRotation: Boolean,
    val shadowOffsetX: Float,
    val shadowOffsetY: Float,
    val shadowUsesFrames: Boolean,
    val backFullFrame: Boolean,
    val turretRotateWithBody: Boolean,
    val fixedFiring: Boolean,
    val melee: Boolean,
    val legLockedToMainTurret: Boolean,
    val renderFingerprint: String,
    val frameRects: List<IntArray>,
    val turrets: List<TurretVisual>,
    val parts: List<PartVisual>,
    val animations: Map<String, AnimationSpec>,
    val movementType: String?,
    val groundingMode: GroundingMode,
    val terrainKind: TerrainKind,
    val underwater: Boolean,
    val targetHeight: Float,
    val targetHeightDrift: Float,
    val moveSpeed: Float,
    val canAttack: Boolean,
    val maxAttackRange: Float,
    val shootDelayTicks: Float,
    val projectiles: Map<String, ProjectileVisual>,
    val effects: EffectLibrary,
    val capabilities: UnitRenderCapabilities,
    val warnings: List<String>,
) {
    val displayName: String get() = name.ifBlank { unitPath.name.substringBeforeLast('.') }

    fun frameSource(frame: Int): IntArray {
        val safe = frame.coerceIn(0, max(0, totalFrames - 1))
        frameRects.getOrNull(safe)?.let { return it }
        val col = if (columns > 0) safe % columns else 0
        val row = if (columns > 0) safe / columns else 0
        return intArrayOf(
            col * frameWidth,
            row * frameHeight,
            frameWidth,
            frameHeight,
        )
    }

    /**
     * Terrain anchor this unit should stand on when the real map background is
     * active. Submarines keep the underwater anchor; aircraft use the air spot;
     * everything else is placed on land.
     */
    val mapAnchorKind: MapAnchorKind
        get() = when {
            underwater -> MapAnchorKind.UNDERWATER
            movementType == "WATER" -> MapAnchorKind.WATER
            movementType == "AIR" || movementType == "HOVER" -> MapAnchorKind.AIR
            else -> MapAnchorKind.LAND
        }

    fun defaultTurretIndex(): Int = turrets.firstOrNull()?.index ?: 0
}

class VisualBuildException(message: String) : Exception(message)

/**
 * Turns the editable [UnitDocument] into an immutable render description.
 *
 * The builder is the only place that maps ini keys to render fields. Keeping it
 * separate from Compose's DrawScope means geometry can be unit-tested with a fake
 * [VisualAssetReader] and the renderer stays a pure function of the visual.
 */
class UnitVisualBuilder(private val reader: VisualAssetReader) {
    fun build(document: UnitDocument, unitPath: ProjectPath): UnitVisual {
        val graphics = document.section("graphics")
            ?: throw VisualBuildException("missing [graphics] section")
        val core = document.section("core")
        val warnings = mutableListOf<String>()
        val capabilities = UnitRenderInspector.inspect(document)

        val bodyRaw = graphics.string("image")
        if (bodyRaw == null || bodyRaw.isNone()) {
            throw VisualBuildException("[graphics] image is missing or NONE")
        }
        val body = reader.loadImage(bodyRaw, unitPath)
            ?: throw VisualBuildException("image not found: $bodyRaw")
        val totalFrames = (graphics.int("total_frames") ?: 1).coerceAtLeast(1)
        val frameWidthOverride = graphics.int("frame_width") ?: -1
        val frameHeightOverride = graphics.int("frame_height") ?: -1
        val frameWidth = if (frameWidthOverride > 0) {
            frameWidthOverride
        } else {
            max(1, body.width / totalFrames)
        }
        val frameHeight = if (frameHeightOverride > 0) frameHeightOverride else body.height
        val columns = max(1, body.width / frameWidth)
        val defaultFrame = (graphics.int("default_frame") ?: 0).coerceIn(0, totalFrames - 1)
        val globalScale = core?.double("globalScale")?.toFloat()?.takeIf { it > 0f } ?: 1f
        val imageScale = graphics.double("imageScale")?.toFloat() ?: 1f
        val scaleTo = graphics.double("scaleImagesTo")?.toFloat() ?: -1f
        val bodyScale = if (scaleTo > 0f) {
            imageScale * (scaleTo * globalScale / frameWidth)
        } else {
            imageScale
        }

        val back = loadOptional(graphics.string("image_back"), unitPath, warnings, "image_back")
        val backFullFrame = graphics.boolean("image_back_always_use_full_image")
        val shadow = loadShadow(graphics, unitPath, body, warnings)
        val shadowUsesFrames = graphics.bool("image_shadow_frames")
            ?: graphics.string("image_shadow")?.equals("AUTO_ANIMATED", true) == true
        val wreak = loadOptional(graphics.string("image_wreak"), unitPath, warnings, "image_wreak")
        val shield = loadOptional(graphics.string("image_shield"), unitPath, warnings, "image_shield")

        val defaultTurretImage = loadOptional(
            graphics.string("image_turret"),
            unitPath,
            warnings,
            "image_turret",
        )
        val scaleTurretTo = graphics.double("scaleTurretImagesTo")?.toFloat() ?: -1f
        val turretImageScale = graphics.double("turretImageScale")?.toFloat() ?: 1f
        val referenceTurretWidth = defaultTurretImage?.width ?: 0
        val turretScale = if (scaleTurretTo > 0f && referenceTurretWidth > 0) {
            turretImageScale * (scaleTurretTo * globalScale / referenceTurretWidth)
        } else {
            turretImageScale
        }
        val teamColorsOnTurret = graphics.boolean("teamColorsOnTurret")
        val teamMode = parseTeamMode(graphics)

        val turretSections = mergeTurretSections(document)
        val attackSection = document.section("attack")
        val unitCanAttackLand = attackSection?.bool("canAttackLandUnits") ?: true
        val unitCanAttackAir = attackSection?.bool("canAttackFlyingUnits") ?: true
        val unitCanAttackUnderwater = attackSection?.bool("canAttackUnderwaterUnits") ?: false
        val attackTurretSize = attackSection?.double("turretSize")?.toFloat()
        val attackTurretTurnSpeed = attackSection?.double("turretTurnSpeed")?.toFloat()
        val attackProjectile = attackSection?.string("projectile")?.takeUnless { it.isNone() }
        val attackShootFlame = attackSection?.string("shoot_flame")?.takeUnless { it.isNone() }
        val attackShootLight = attackSection?.string("shoot_light")
            ?.takeUnless { it.isNone() }
            ?.let(::parseColor)
        val fixedFiring = attackSection?.boolean("isFixedFiring") ?: false
        val turretRotateWithBody = attackSection?.bool("turretRotateWithBody") ?: true
        val melee = attackSection?.boolean("isMelee") ?: false
        val turrets = if (turretSections.isEmpty()) {
            if (defaultTurretImage != null || capabilities.canAttack) {
                listOf(
                    TurretVisual(
                        index = 0,
                        name = "core",
                        x = 0f,
                        y = 0f,
                        height = 0f,
                        yAxisScaling = 1f,
                        barrelY = attackTurretSize ?: 0f,
                        barrelX = 0f,
                        drawOffsetX = 0f,
                        drawOffsetY = 0f,
                        recoilOffset = 0f,
                        recoilOutTime = 4f,
                        recoilReturnTime = 7f,
                        turnSpeed = attackTurretTurnSpeed ?: 4f,
                        idleDir = 0f,
                        image = defaultTurretImage,
                        invisible = false,
                        applyTeamColors = teamColorsOnTurret,
                        attachedTo = null,
                        projectileKey = attackProjectile,
                        shootFlame = attackShootFlame,
                        shootLightColor = attackShootLight,
                        canShoot = true,
                        canAttackLand = unitCanAttackLand,
                        canAttackAir = unitCanAttackAir,
                        canAttackUnderwater = unitCanAttackUnderwater,
                    ),
                )
            } else {
                emptyList()
            }
        } else {
            val raw = turretSections.mapIndexed { index, section ->
                val ownRaw = section.string("image")
                val image = when {
                    ownRaw == null -> defaultTurretImage
                    ownRaw.isNone() -> null
                    else -> reader.loadImage(ownRaw, unitPath).also {
                        if (it == null) warnings += "turret image not found: $ownRaw"
                    }
                }
                val applyTeam = section.bool("image_applyTeamColors") ?: teamColorsOnTurret
                val projectile = section.string("projectile")?.takeUnless { it.isNone() }
                TurretVisual(
                    index = index,
                    name = section.name,
                    x = section.double("x")?.toFloat() ?: 0f,
                    y = section.double("y")?.toFloat() ?: 0f,
                    height = section.double("height")?.toFloat() ?: 0f,
                    yAxisScaling = section.double("yAxisScaling")?.toFloat() ?: 1f,
                    barrelY = (section.double("barrelY") ?: section.double("size"))?.toFloat()
                        ?: attackTurretSize ?: 0f,
                    barrelX = section.double("barrelX")?.toFloat() ?: 0f,
                    drawOffsetX = section.double("image_drawOffsetX")?.toFloat() ?: 0f,
                    drawOffsetY = section.double("image_drawOffsetY")?.toFloat() ?: 0f,
                    recoilOffset = section.double("recoilOffset")?.toFloat() ?: 0f,
                    recoilOutTime = section.double("recoilOutTime")?.toFloat() ?: 4f,
                    recoilReturnTime = section.double("recoilReturnTime")?.toFloat() ?: 7f,
                    turnSpeed = section.double("turnSpeed")?.toFloat()
                        ?: attackTurretTurnSpeed ?: 4f,
                    idleDir = section.double("idleDir")?.toFloat() ?: 0f,
                    image = image,
                    invisible = section.boolean("invisible"),
                    applyTeamColors = applyTeam,
                    attachedTo = null,
                    projectileKey = projectile,
                    shootFlame = section.string("shoot_flame")?.takeUnless { it.isNone() },
                    shootLightColor = section.string("shoot_light")
                        ?.takeUnless { it.isNone() }
                        ?.let(::parseColor),
                    canShoot = section.bool("canShoot") ?: true,
                    canAttackLand = section.bool("canAttackLandUnits") ?: unitCanAttackLand,
                    canAttackAir = section.bool("canAttackFlyingUnits") ?: unitCanAttackAir,
                    canAttackUnderwater = section.bool("canAttackUnderwaterUnits") ?: unitCanAttackUnderwater,
                    idleSpin = section.double("idleSpin")?.toFloat() ?: 0f,
                    idleSweepAngle = section.double("idleSweepAngle")?.toFloat() ?: 0f,
                    idleSweepSpeed = section.double("idleSweepSpeed")?.toFloat() ?: 0f,
                    idleSweepDelay = section.double("idleSweepDelay")?.toFloat() ?: 0f,
                    chargeImage = loadOptional(
                        section.string("chargeEffectImage"),
                        unitPath,
                        warnings,
                        "chargeEffectImage",
                    ),
                    warmupTicks = section.double("warmup")?.toFloat() ?: 0f,
                )
            }
            raw.map { turret ->
                val attach = turretSections[turret.index].string("attachedTo")
                val target = attach?.let { value ->
                    turretSections.indexOfFirst { candidate ->
                        candidate.name == value ||
                            candidate.name == "turret_$value" ||
                            candidate.name.substringAfterLast('_') == value.substringAfterLast('_')
                    }.takeIf { it >= 0 }
                }
                turret.copy(attachedTo = target)
            }
        }

        val parts = buildParts(document, unitPath, warnings)
        val animations = buildAnimations(document)
        val frameRects = List(totalFrames) { index ->
            val col = if (columns > 0) index % columns else 0
            val row = if (columns > 0) index / columns else 0
            intArrayOf(col * frameWidth, row * frameHeight, frameWidth, frameHeight)
        }
        val movement = document.section("movement")
        val movementType = movement?.string("movementType")
            ?.takeUnless { it.isNone() }
            ?.uppercase()
        val groundingMode = when (movement?.string("landOnGround")?.lowercase()) {
            "true", "yes", "1", "onlyidle", "only_idle" -> GroundingMode.ON_IDLE
            else -> GroundingMode.NEVER
        }
        val explicitTargetHeight = movement?.double("targetHeight")?.toFloat() ?: 0f
        // The bomber declares no targetHeight; air units still need a visible
        // take-off height. Derive one from the frame instead of dropping them
        // back onto the ground.
        val targetHeight = if (explicitTargetHeight != 0f) {
            explicitTargetHeight
        } else if (movementType == "AIR" || movementType == "HOVER") {
            max(16f, frameHeight * 0.55f)
        } else {
            0f
        }
        val targetHeightDrift = movement?.double("targetHeightDrift")?.toFloat() ?: 0f
        val moveSpeed = movement?.double("moveSpeed")?.toFloat() ?: 0f
        val terrainKind = if (movementType == "WATER") TerrainKind.WATER else TerrainKind.GRASS
        val underwater = movementType == "WATER" && explicitTargetHeight < 0f
        val legLockedToMainTurret = graphics.boolean("lock_leg_rotation_with_main_turret")
        val attack = attackSection
        val projectiles = document.sections
            .filter { it.name.startsWith("projectile_") }
            .mapIndexed { index, section ->
                val key = section.name.removePrefix("projectile_").ifBlank { index.toString() }
                key to ProjectileVisual(
                    index = index,
                    frame = section.int("frame") ?: 0,
                    speed = section.double("speed")?.toFloat() ?: 0f,
                    life = section.double("life")?.toFloat() ?: 0f,
                    drawSize = section.double("drawSize")?.toFloat() ?: 1f,
                    explodeEffect = section.string("explodeEffect"),
                    trailEffect = section.string("trailEffect"),
                    instant = section.boolean("instant"),
                    laserEffect = section.boolean("laserEffect"),
                    color = section.string("color")?.let(::parseColor),
                )
            }
            .toMap()

        return UnitVisual(
            name = core?.string("name") ?: unitPath.name.substringBeforeLast('.'),
            unitPath = unitPath,
            body = body,
            back = back,
            shadow = shadow,
            wreak = wreak,
            shield = shield,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            columns = columns,
            totalFrames = totalFrames,
            defaultFrame = defaultFrame,
            bodyScale = bodyScale,
            turretScale = turretScale,
            offsetX = graphics.double("image_offsetX")?.toFloat() ?: 0f,
            offsetY = graphics.double("image_offsetY")?.toFloat() ?: 0f,
            offsetHeight = graphics.double("image_offsetH")?.toFloat() ?: 0f,
            globalScale = globalScale,
            teamMode = teamMode,
            rotateWithDirection = graphics.bool("rotate_with_direction") ?: true,
            lockBodyRotation = graphics.boolean("lock_body_rotation_with_main_turret"),
            lockShadowRotation = graphics.bool("lock_shadow_rotation_with_main_turret")
                ?: graphics.boolean("lock_body_rotation_with_main_turret"),
            shadowOffsetX = graphics.double("shadowOffsetX")?.toFloat() ?: 0f,
            shadowOffsetY = graphics.double("shadowOffsetY")?.toFloat() ?: 0f,
            shadowUsesFrames = shadowUsesFrames,
            backFullFrame = backFullFrame,
            turretRotateWithBody = turretRotateWithBody,
            fixedFiring = fixedFiring,
            melee = melee,
            legLockedToMainTurret = legLockedToMainTurret,
            renderFingerprint = UnitRenderFields.fingerprint(document),
            frameRects = frameRects,
            turrets = turrets,
            parts = parts,
            animations = animations,
            movementType = movementType,
            groundingMode = groundingMode,
            terrainKind = terrainKind,
            underwater = underwater,
            targetHeight = targetHeight,
            targetHeightDrift = targetHeightDrift,
            moveSpeed = moveSpeed,
            canAttack = capabilities.canAttack,
            maxAttackRange = attack?.double("maxAttackRange")?.toFloat() ?: 130f,
            shootDelayTicks = attack?.double("shootDelay")?.toFloat() ?: 60f,
            projectiles = projectiles,
            effects = loadEffects(),
            capabilities = capabilities,
            warnings = warnings,
        )
    }

    private fun loadShadow(
        graphics: UnitSection?,
        unitPath: ProjectPath,
        body: VisualTexture,
        warnings: MutableList<String>,
    ): VisualTexture? {
        val raw = graphics?.string("image_shadow") ?: return null
        return when {
            raw.isNone() -> null
            raw.equals("AUTO", true) || raw.equals("AUTO_ANIMATED", true) -> body
            else -> reader.loadImage(raw, unitPath).also {
                if (it == null) warnings += "shadow image not found: $raw"
            }
        }
    }

    private fun loadOptional(
        raw: String?,
        unitPath: ProjectPath,
        warnings: MutableList<String>,
        key: String,
    ): VisualTexture? {
        if (raw == null || raw.isNone()) return null
        return reader.loadImage(raw, unitPath).also {
            if (it == null) warnings += "$key image not found: $raw"
        }
    }

    /**
     * Resolves `[turret_N] copyFrom: M` locally. The reference ini format uses
     * it to share flags/projectiles between turrets; without this a copied
     * anti-air turret would silently inherit the unit's land-attack defaults.
     */
    private fun mergeTurretSections(document: UnitDocument): List<UnitSection> {
        val sections = document.sections.filter { it.name.startsWith("turret_") }
        val byName = sections.associateBy { it.name }
        val resolved = mutableMapOf<String, UnitSection>()

        fun resolve(section: UnitSection, visiting: Set<String>): UnitSection {
            resolved[section.name]?.let { return it }
            if (section.name in visiting) return section
            val raw = section.string("copyFrom") ?: return section
            val parentName = "turret_$raw"
            val parent = byName[parentName]
                ?: byName.entries.firstOrNull { (_, candidate) ->
                    candidate.name.substringAfterLast('_') == raw.substringAfterLast('_') &&
                        candidate.name != section.name
                }?.value
                ?: return section
            val inherited = resolve(parent, visiting + section.name).properties
                .filter { property ->
                    // A mount can be canShoot=false while its copied torpedo
                    // child still fires; keep that override on the child only.
                    property.key != "canShoot" &&
                        section.properties.none { it.key == property.key }
                }
            val merged = section.copy(properties = inherited + section.properties)
            resolved[section.name] = merged
            return merged
        }

        return sections.map { resolve(it, emptySet()) }
    }

    private fun buildParts(
        document: UnitDocument,
        unitPath: ProjectPath,
        warnings: MutableList<String>,
    ): List<PartVisual> {
        return document.sections.mapNotNull { section ->
            val isArm = section.name.startsWith("arm_")
            val isLeg = section.name.startsWith("leg_")
            if (!isArm && !isLeg) return@mapNotNull null
            val raw = section.string("image_end") ?: return@mapNotNull null
            if (raw.isNone()) return@mapNotNull null
            val image = reader.loadImage(raw, unitPath)
            if (image == null) {
                warnings += "${section.name} image_end not found: $raw"
                return@mapNotNull null
            }
            PartVisual(
                name = section.name,
                isArm = isArm,
                x = section.double("x")?.toFloat() ?: 0f,
                y = section.double("y")?.toFloat() ?: 0f,
                image = image,
                endDirOffset = section.double("endDirOffset")?.toFloat() ?: 0f,
                spinRate = section.double("spinRate")?.toFloat() ?: 0f,
                drawOverBody = section.boolean("drawOverBody"),
                alpha = (section.double("alpha")?.toFloat() ?: 1f).coerceIn(0f, 1f),
                applyTeamColors = section.boolean("image_end_teamColors"),
                hidden = section.boolean("hidden"),
            )
        }
    }

    private fun buildAnimations(document: UnitDocument): Map<String, AnimationSpec> {
        val result = linkedMapOf<String, AnimationSpec>()
        document.sections
            .filter { it.name.startsWith("animation_") }
            .forEach { section ->
                val name = section.name.removePrefix("animation_")
                if (name.isEmpty()) return@forEach
                val start = section.int("start") ?: 0
                val end = section.int("end") ?: -1
                if (end < start) return@forEach
                result[name] = AnimationSpec(
                    name = name,
                    start = start,
                    end = end,
                    speed = section.double("speed")?.toFloat() ?: 40f,
                    pingPong = section.boolean("pingPong"),
                    scaleStart = section.double("scale_start")?.toFloat() ?: 1f,
                    scaleEnd = section.double("scale_end")?.toFloat() ?: 1f,
                    actions = section.string("onActions")
                        ?.split(',')
                        ?.map { it.trim().lowercase() }
                        ?.filter { it.isNotEmpty() }
                        ?.toSet()
                        ?: emptySet(),
                )
            }
        val graphics = document.section("graphics") ?: return result
        listOf("moving", "idle", "attack").forEach { name ->
            val start = graphics.int("animation_${name}_start") ?: return@forEach
            result[name] = AnimationSpec(
                name = name,
                start = start,
                end = graphics.int("animation_${name}_end") ?: start,
                speed = graphics.double("animation_${name}_speed")?.toFloat() ?: 40f,
                pingPong = graphics.boolean("animation_${name}_pingPong"),
                scaleStart = graphics.double("animation_${name}_scale_start")?.toFloat() ?: 1f,
                scaleEnd = graphics.double("animation_${name}_scale_end")?.toFloat() ?: 1f,
            )
        }
        return result
    }

    private fun loadEffects(): EffectLibrary {
        fun sprite(path: String, frameWidth: Int, frameHeight: Int, frames: Int): Sprite? {
            val texture = reader.loadKitImage(path) ?: return null
            val actualFrames = if (frames > 1) {
                min(frames, max(1, texture.width / frameWidth))
            } else {
                1
            }
            return Sprite(texture, frameWidth, frameHeight, actualFrames)
        }
        return EffectLibrary(
            light = sprite("effects/light_50.png", 50, 50, 1),
            flame = sprite("effects/flame.png", 20, 25, 5),
            explosion = sprite("effects/explode_big.png", 40, 49, 14),
            dust = sprite("effects/dust.png", 20, 25, 4),
            smoke = sprite("effects/smoke_black.png", 50, 40, 2),
            shockwave = sprite("effects/shockwave.png", 50, 50, 1),
            projectile = sprite("effects/projectiles.png", 20, 20, 12),
        )
    }

    private fun parseTeamMode(graphics: UnitSection?): TeamColorMode {
        val explicit = graphics?.string("teamColoringMode")
        if (explicit != null) return TeamColorMode.parse(explicit)
        return if (graphics?.boolean("teamColorsUseHue") == true) {
            TeamColorMode.HUE_ADD
        } else {
            TeamColorMode.PURE_GREEN
        }
    }
}

internal fun parseColor(raw: String): Int? {
    var value = raw.trim()
    if (value.startsWith("#")) value = value.substring(1)
    if (value.length == 8) value = value.substring(2) // AARRGGBB -> RRGGBB
    if (value.length != 6) return null
    return value.toLongOrNull(16)?.toInt()?.let { rgb ->
        0xFF000000.toInt() or rgb
    }
}

internal fun String.isNone(): Boolean = trim().equals("NONE", ignoreCase = true)

internal fun UnitSection.string(key: String): String? =
    property(key)?.value?.trim()?.takeIf { it.isNotEmpty() }

internal fun UnitSection.bool(key: String): Boolean? =
    string(key)?.let { value ->
        when (value.lowercase()) {
            "true", "yes", "1" -> true
            "false", "no", "0" -> false
            else -> null
        }
    }

internal fun UnitSection.boolean(key: String): Boolean = bool(key) == true

internal fun UnitSection.int(key: String): Int? =
    string(key)?.let { value -> value.substringBefore(' ').toIntOrNull() }

internal fun UnitSection.double(key: String): Double? =
    string(key)?.let { value -> value.substringBefore(' ').toDoubleOrNull() }
