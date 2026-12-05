package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PreviewMode {
    STATIC,
    MOVE,
    ATTACK,
}

data class UnitRenderOptions(
    val mode: PreviewMode = PreviewMode.STATIC,
    val teamIndex: Int = 1,
    val timeSeconds: Float = 0f,
    val bodyAngle: Float = 0f,
    val turretAngle: Float? = null,
    /** Scene zoom applied to the map, the unit and every attached effect. */
    val zoom: Float = 1f,
    /** Base pixels per source pixel before [zoom]; 4× at zoom 1. */
    val unitScale: Float = 4f,
    /** What the attack dummy represents; decides which turrets may engage. */
    val targetKind: AttackTargetKind = AttackTargetKind.LAND,
    val showDebug: Boolean = false,
)

data class UnitPose(
    val origin: Offset,
    val bodyAngle: Float,
    val turretAngles: List<Float>,
    val animation: AnimationSample?,
    val altitude: Float,
    val recoil: List<Float>,
    val targetAngle: Float?,
    val targetLocal: Offset?,
    val movePhase: Float,
)

object UnitRenderer {
    fun computePose(
        visual: UnitVisual,
        options: UnitRenderOptions,
        viewport: Size,
    ): UnitPose {
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        var origin = center
        var bodyAngle = options.bodyAngle
        var targetAngle: Float? = null
        var movePhase = 0f
        var targetLocal: Offset? = null
        when (options.mode) {
            PreviewMode.STATIC -> Unit
            PreviewMode.MOVE -> {
                val t = options.timeSeconds
                val radiusX = min(viewport.width * 0.18f, 150f)
                val radiusY = min(viewport.height * 0.13f, 80f)
                // moveSpeed is in pixels/tick in the game; use it to keep slow
                // and fast units visibly different on the preview path.
                val speed = if (visual.moveSpeed > 0f) {
                    0.45f + visual.moveSpeed.coerceIn(0f, 4f) * 0.18f
                } else {
                    0.8f
                }
                val a = t * speed
                origin = center + Offset(cos(a) * radiusX, sin(a * 1.1f) * radiusY)
                val next = center + Offset(cos(a + 0.02f) * radiusX, sin((a + 0.02f) * 1.1f) * radiusY)
                bodyAngle = Math.toDegrees(atan2((next.y - origin.y).toDouble(), (next.x - origin.x).toDouble()))
                    .toFloat()
                movePhase = a
            }

            PreviewMode.ATTACK -> {
                val angle = options.turretAngle ?: -35f
                targetAngle = angle
                val distance = min(
                    viewport.width / max(0.2f, options.sceneScale()) * 0.38f,
                    visual.maxAttackRange * 1.15f,
                )
                targetLocal = Offset(
                    cos(Math.toRadians(angle.toDouble())).toFloat() * distance,
                    sin(Math.toRadians(angle.toDouble())).toFloat() * distance,
                )
                // Units with isFixedFiring must point the whole hull at the
                // target; their turrets are mounts, not independent guns.
                if (visual.fixedFiring) bodyAngle = angle
            }
        }
        val action = when (options.mode) {
            PreviewMode.STATIC -> "idle"
            PreviewMode.MOVE -> "move"
            PreviewMode.ATTACK -> "attack"
        }
        val animationName = when (options.mode) {
            PreviewMode.STATIC -> "idle"
            PreviewMode.MOVE -> "moving"
            PreviewMode.ATTACK -> if (visual.animations.containsKey("attack")) "attack" else "idle"
        }
        val animation = visual.animations.values
            .firstOrNull { action in it.actions }
            ?.sample(options.timeSeconds, visual.defaultFrame)
            ?: visual.animations[animationName]?.sample(options.timeSeconds, visual.defaultFrame)
        val airCapable = visual.movementType == "AIR" || visual.movementType == "HOVER"
        // Bomber-style units sit on the ground while idle and take off for
        // movement/attack. Air units without landOnGround stay airborne.
        val airborne = airCapable &&
            (!visual.groundingMode.landsWhenIdle ||
                options.mode == PreviewMode.MOVE ||
                options.mode == PreviewMode.ATTACK)
        val baseAltitude = when {
            airborne -> visual.targetHeight
            // Submarines use a negative targetHeight; keep them below the
            // water surface instead of flattening them to y = 0.
            visual.underwater -> visual.targetHeight
            else -> 0f
        }
        // Air/hover units breathe up and down in place. targetHeightDrift is the
        // amplitude; the kit files use it but the reference docs do not mention it.
        val phase = (visual.unitPath.value.hashCode() % 628) / 100f
        val bob = if (baseAltitude != 0f && visual.targetHeightDrift > 0f) {
            sin(options.timeSeconds * 2.4f + phase) * visual.targetHeightDrift
        } else {
            0f
        }
        val alt = baseAltitude + bob

        // Start every turret at its idle angle, including idleSpin/idleSweep
        // mounts such as missile pods, then let only the turrets that can
        // actually engage the current target turn towards it.
        val turretBase = if (visual.turretRotateWithBody) bodyAngle else 0f
        val turretAngles = visual.turrets.map {
            turretBase + it.idleDir + idleTurretOffset(it, options.timeSeconds)
        }.toMutableList()
        if (options.mode == PreviewMode.ATTACK && targetLocal != null && !visual.fixedFiring) {
            val targetPoint = targetLocal
            val zeroRecoil = visual.turrets.map { 0f }
            val basePose = UnitPose(
                origin = center,
                bodyAngle = bodyAngle,
                turretAngles = turretAngles.toList(),
                animation = null,
                altitude = alt,
                recoil = zeroRecoil,
                targetAngle = null,
                targetLocal = null,
                movePhase = 0f,
            )
            val baseBodyRot = when {
                !visual.rotateWithDirection -> 0f
                visual.lockBodyRotation -> targetAngle ?: bodyAngle
                else -> bodyAngle
            }
            val positions = turretPositions(visual, basePose, baseBodyRot)
            visual.turrets.forEachIndexed { index, turret ->
                if (turret.canAttack(options.targetKind)) {
                    turretAngles[index] = angleTo(
                        positions.getOrElse(index) { Offset.Zero },
                        targetPoint,
                    )
                }
            }
        }

        val recoil = if (options.mode == PreviewMode.ATTACK) {
            visual.turrets.map { turret ->
                if (turret.canAttack(options.targetKind)) {
                    recoilAt(turret, (options.timeSeconds * 60f) % max(1f, visual.shootDelayTicks))
                } else {
                    0f
                }
            }
        } else {
            visual.turrets.map { 0f }
        }
        return UnitPose(
            origin = origin,
            bodyAngle = bodyAngle,
            turretAngles = turretAngles,
            animation = animation,
            altitude = alt,
            recoil = recoil,
            targetAngle = targetAngle,
            targetLocal = targetLocal,
            movePhase = movePhase,
        )
    }

    private fun idleTurretOffset(turret: TurretVisual, timeSeconds: Float): Float {
        var offset = 0f
        if (turret.idleSpin != 0f) {
            // idleSpin is degrees per tick, like turnSpeed.
            offset += turret.idleSpin * timeSeconds * 60f
        }
        if (turret.idleSweepAngle != 0f) {
            val speed = if (turret.idleSweepSpeed != 0f) turret.idleSweepSpeed else 0.3f
            val delaySeconds = max(0f, turret.idleSweepDelay) / 60f
            offset += sin((timeSeconds + delaySeconds) * speed * 6f) * turret.idleSweepAngle
        }
        return offset
    }

    fun DrawScope.drawUnit(
        visual: UnitVisual,
        options: UnitRenderOptions,
        pose: UnitPose,
        viewport: Size,
        tintCache: TeamTintCache,
    ) {
        val frame = pose.animation?.frame ?: visual.defaultFrame
        val frameScale = pose.animation?.scale ?: 1f
        val bodyRot = bodyRotation(visual, pose)
        val shadowRot = if (!visual.rotateWithDirection) 0f else if (visual.lockShadowRotation) {
            pose.turretAngles.firstOrNull() ?: bodyRot
        } else {
            bodyRot
        }
        val sceneScale = options.sceneScale()
        withTransform({
            translate(pose.origin.x, pose.origin.y)
            scale(sceneScale, sceneScale, Offset.Zero)
        }) {
            if (visual.shadow != null) {
                drawFrame(
                    texture = visual.shadow,
                    frame = visual.frameSource(if (visual.shadowUsesFrames) frame else 0),
                    center = Offset(visual.shadowOffsetX, visual.shadowOffsetY),
                    angle = shadowRot + 90f,
                    scale = visual.bodyScale * frameScale,
                    alpha = if (visual.underwater) 0.28f else 0.5f,
                    colorFilter = ColorFilter.tint(Color.Black, BlendMode.SrcIn),
                )
            }
            val bodyCenter = Offset(
                visual.offsetX,
                visual.offsetY - visual.offsetHeight - pose.altitude,
            )
            val turretPositions = turretPositions(visual, pose, bodyRot)
            if (options.mode == PreviewMode.MOVE) {
                drawDust(visual, options, pose, bodyRot, under = true)
            }
            val partRot = if (visual.legLockedToMainTurret) {
                pose.turretAngles.firstOrNull() ?: bodyRot
            } else {
                bodyRot
            }
            visual.parts.filterNot { it.drawOverBody }.forEach { part ->
                drawPart(part, partRot, options, pose, visual, tintCache)
            }
            // Layered buildings use image_back as the bottom half and image as
            // the top/front half. It must be drawn before the body, not after.
            visual.back?.let { back ->
                val backFrame = if (visual.backFullFrame) {
                    intArrayOf(0, 0, back.width, back.height)
                } else {
                    visual.frameSource(frame)
                }
                drawFrame(
                    texture = VisualTexture(
                        back.path,
                        tintCache.tinted(back, options.teamIndex, visual.teamMode),
                    ),
                    frame = backFrame,
                    center = bodyCenter,
                    angle = bodyRot + 90f,
                    scale = visual.bodyScale * frameScale,
                )
            }
            val bodyTint = tintCache.tinted(visual.body, options.teamIndex, visual.teamMode)
            val bodyFrame = visual.frameSource(frame)
            drawFrame(
                texture = VisualTexture(visual.body.path, bodyTint),
                frame = bodyFrame,
                center = bodyCenter,
                angle = bodyRot + 90f,
                scale = visual.bodyScale * frameScale,
            )
            visual.turrets.forEach { turret ->
                if (turret.invisible || turret.image == null) return@forEach
                val angle = pose.turretAngles.getOrElse(turret.index) { bodyRot }
                val texture = if (turret.applyTeamColors) {
                    VisualTexture(turret.image.path, tintCache.tinted(turret.image, options.teamIndex, visual.teamMode))
                } else {
                    turret.image
                }
                drawFrame(
                    texture = texture,
                    frame = intArrayOf(0, 0, texture.width, texture.height),
                    center = turretPositions.getOrElse(turret.index) { Offset.Zero },
                    angle = angle + 90f,
                    scale = visual.turretScale,
                    offset = Offset(-turret.drawOffsetX, -turret.drawOffsetY),
                )
            }
            visual.parts.filter { it.drawOverBody }.forEach { part ->
                drawPart(part, partRot, options, pose, visual, tintCache)
            }
            if (options.mode == PreviewMode.ATTACK) {
                drawTurretCharges(visual, options, pose, turretPositions)
            }
            if (visual.underwater) {
                drawUnderwaterMask(
                    visual = visual,
                    options = options,
                    pose = pose,
                    bodyRot = bodyRot,
                    turretPositions = turretPositions,
                    bodyCenter = bodyCenter,
                    frame = frame,
                    frameScale = frameScale,
                )
            }
            visual.shield?.let { shield ->
                drawFrame(
                    texture = shield,
                    frame = intArrayOf(0, 0, shield.width, shield.height),
                    center = bodyCenter,
                    angle = bodyRot + 90f,
                    scale = visual.bodyScale,
                    alpha = 0.42f,
                    blendMode = BlendMode.Plus,
                )
            }
            if (options.mode == PreviewMode.ATTACK) {
                drawAttackEffects(visual, options, pose, bodyRot)
            } else if (options.mode == PreviewMode.MOVE) {
                drawDust(visual, options, pose, bodyRot, under = false)
            }
            if (options.showDebug) {
                drawDebug(visual, pose, bodyRot, turretPositions)
            }
        }
    }

    fun bodyRotation(visual: UnitVisual, pose: UnitPose): Float {
        if (!visual.rotateWithDirection) return 0f
        return if (visual.lockBodyRotation) {
            pose.turretAngles.firstOrNull() ?: pose.bodyAngle
        } else {
            pose.bodyAngle
        }
    }

    fun turretPositions(visual: UnitVisual, pose: UnitPose, bodyRot: Float): List<Offset> {
        val positions = arrayOfNulls<Offset>(max(1, visual.turrets.size))
        val rad = Math.toRadians(bodyRot.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        visual.turrets.forEach { turret ->
            val parent = turret.attachedTo?.let { positions.getOrNull(it) } ?: Offset.Zero
            val local = Offset(
                c * turret.y - s * turret.x,
                (s * turret.y + c * turret.x) * turret.yAxisScaling,
            ) * visual.globalScale
            var position = parent + local
            val angle = pose.turretAngles.getOrElse(turret.index) { bodyRot }
            val recoil = pose.recoil.getOrElse(turret.index) { 0f }
            if (recoil != 0f) {
                val ar = Math.toRadians(angle.toDouble())
                position += Offset(cos(ar).toFloat(), sin(ar).toFloat()) * recoil * visual.globalScale
            }
            // Turrets sit on the body; they must follow the air-unit altitude bob.
            positions[turret.index] = position - Offset(0f, pose.altitude)
        }
        return visual.turrets.map { positions.getOrNull(it.index) ?: Offset.Zero }
    }

    /**
     * Submarines use a translucent silhouette mask instead of a flat screen
     * overlay, so the cyan tint only covers the hull/turrets/rotors and the
     * water behind them stays visible.
     */
    private fun DrawScope.drawUnderwaterMask(
        visual: UnitVisual,
        options: UnitRenderOptions,
        pose: UnitPose,
        bodyRot: Float,
        turretPositions: List<Offset>,
        bodyCenter: Offset,
        frame: Int,
        frameScale: Float,
    ) {
        val mask = ColorFilter.tint(Color(0xFF51C4D6), BlendMode.SrcIn)
        val pulse = 0.03f * sin(options.timeSeconds * 1.7f)
        val alpha = (0.24f + pulse).coerceIn(0.18f, 0.3f)
        visual.back?.let { back ->
            drawFrame(
                texture = back,
                frame = if (visual.backFullFrame) {
                    intArrayOf(0, 0, back.width, back.height)
                } else {
                    visual.frameSource(frame)
                },
                center = bodyCenter,
                angle = bodyRot + 90f,
                scale = visual.bodyScale * frameScale,
                alpha = alpha,
                colorFilter = mask,
            )
        }
        drawFrame(
            texture = visual.body,
            frame = visual.frameSource(frame),
            center = bodyCenter,
            angle = bodyRot + 90f,
            scale = visual.bodyScale * frameScale,
            alpha = alpha,
            colorFilter = mask,
        )
        visual.turrets.forEach { turret ->
            val image = turret.image ?: return@forEach
            if (turret.invisible) return@forEach
            drawFrame(
                texture = image,
                frame = intArrayOf(0, 0, image.width, image.height),
                center = turretPositions.getOrElse(turret.index) { Offset.Zero },
                angle = pose.turretAngles.getOrElse(turret.index) { bodyRot } + 90f,
                scale = visual.turretScale,
                alpha = alpha,
                colorFilter = mask,
                offset = Offset(-turret.drawOffsetX, -turret.drawOffsetY),
            )
        }
        visual.parts.forEach { part ->
            val image = part.image ?: return@forEach
            if (part.hidden) return@forEach
            val rad = Math.toRadians(bodyRot.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val position = Offset(
                c * part.y - s * part.x,
                s * part.y + c * part.x - pose.altitude,
            )
            drawFrame(
                texture = image,
                frame = intArrayOf(0, 0, image.width, image.height),
                center = position,
                angle = bodyRot + part.endDirOffset + part.spinRate * options.timeSeconds * 60f,
                scale = visual.bodyScale,
                alpha = part.alpha * alpha,
                colorFilter = mask,
            )
        }
    }

    /**
     * Turrets with `chargeEffectImage` show a scaling glow during the warmup
     * ticks before a shot. The cycle is deterministic, like every other effect.
     */
    private fun DrawScope.drawTurretCharges(
        visual: UnitVisual,
        options: UnitRenderOptions,
        pose: UnitPose,
        turretPositions: List<Offset>,
    ) {
        val cycle = max(1f, visual.shootDelayTicks)
        val tick = ((options.timeSeconds * 60f) % cycle + cycle) % cycle
        visual.turrets.forEach { turret ->
            val image = turret.chargeImage ?: return@forEach
            if (turret.invisible || !turret.canAttack(options.targetKind)) return@forEach
            val warmup = turret.warmupTicks
            if (warmup <= 0f) return@forEach
            val start = cycle - warmup
            if (tick < start) return@forEach
            val progress = ((tick - start) / warmup).coerceIn(0f, 1f)
            drawFrame(
                texture = image,
                frame = intArrayOf(0, 0, image.width, image.height),
                center = turretPositions.getOrElse(turret.index) { Offset.Zero },
                angle = pose.turretAngles.getOrElse(turret.index) { pose.bodyAngle } + 90f,
                scale = visual.turretScale * (0.7f + progress * 0.55f),
                alpha = 0.25f + progress * 0.75f,
                blendMode = BlendMode.Plus,
            )
        }
    }

    private fun DrawScope.drawPart(
        part: PartVisual,
        partRot: Float,
        options: UnitRenderOptions,
        pose: UnitPose,
        visual: UnitVisual,
        tintCache: TeamTintCache,
    ) {
        if (part.hidden || part.image == null) return
        val rad = Math.toRadians(partRot.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val position = Offset(
            c * part.y - s * part.x,
            s * part.y + c * part.x - pose.altitude,
        )
        val angle = partRot + part.endDirOffset + part.spinRate * options.timeSeconds * 60f
        val texture = if (part.applyTeamColors) {
            VisualTexture(part.image.path, tintCache.tinted(part.image, options.teamIndex, visual.teamMode))
        } else {
            part.image
        }
        drawFrame(
            texture = texture,
            frame = intArrayOf(0, 0, texture.width, texture.height),
            center = position,
            angle = angle,
            scale = visual.bodyScale,
            alpha = part.alpha,
        )
    }

    private fun DrawScope.drawDebug(
        visual: UnitVisual,
        pose: UnitPose,
        bodyRot: Float,
        turretPositions: List<Offset>,
    ) {
        drawCircle(Color.Cyan.copy(alpha = 0.9f), radius = 3f, center = Offset.Zero, style = Stroke(1.5f))
        drawLine(Color.Cyan, Offset.Zero, Offset(cos(Math.toRadians(bodyRot.toDouble())).toFloat(),
            sin(Math.toRadians(bodyRot.toDouble())).toFloat()) * 28f, strokeWidth = 1.5f)
        turretPositions.forEach { drawCircle(Color.Yellow, 2.5f, it) }
        drawRect(
            color = Color.Magenta.copy(alpha = 0.6f),
            topLeft = Offset(-visual.frameWidth * visual.bodyScale / 2f, -visual.frameHeight * visual.bodyScale / 2f),
            size = Size(visual.frameWidth * visual.bodyScale, visual.frameHeight * visual.bodyScale),
            style = Stroke(1f),
        )
    }

    private fun recoilAt(turret: TurretVisual, tick: Float): Float {
        if (turret.recoilOffset == 0f) return 0f
        val out = max(0.001f, turret.recoilOutTime)
        val back = max(0.001f, turret.recoilReturnTime)
        return when {
            tick < out -> (tick / out) * turret.recoilOffset
            tick < out + back -> turret.recoilOffset - ((tick - out) / back) * turret.recoilOffset
            else -> 0f
        }
    }
}

/**
 * One scale for everything in the preview scene. [unitScale] is the base
 * sprite magnification (4× by default); [zoom] is the user camera zoom. Both
 * the terrain and the unit use this value so zooming changes the whole scene
 * instead of only the background.
 */
internal fun UnitRenderOptions.sceneScale(): Float =
    (unitScale * zoom.coerceIn(0.25f, 8f)).coerceIn(0.25f, 32f)

internal fun DrawScope.drawFrame(
    texture: VisualTexture,
    frame: IntArray,
    center: Offset,
    angle: Float,
    scale: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
    blendMode: BlendMode = BlendMode.SrcOver,
    offset: Offset = Offset.Zero,
) {
    val width = frame[2]
    val height = frame[3]
    if (width <= 0 || height <= 0 || scale <= 0f) return
    withTransform({
        translate(center.x, center.y)
        rotate(angle, Offset.Zero)
        translate(offset.x, offset.y)
        scale(scale, scale, Offset.Zero)
    }) {
        drawImage(
            image = texture.bitmap,
            srcOffset = IntOffset(frame[0], frame[1]),
            srcSize = IntSize(width, height),
            dstOffset = IntOffset(-width / 2, -height / 2),
            dstSize = IntSize(width, height),
            alpha = alpha,
            colorFilter = colorFilter,
            blendMode = blendMode,
            filterQuality = FilterQuality.None,
        )
    }
}

internal fun DrawScope.drawSprite(
    sprite: Sprite,
    frameIndex: Int,
    center: Offset,
    angle: Float,
    scale: Float,
    alpha: Float,
    colorFilter: ColorFilter? = null,
    blendMode: BlendMode = BlendMode.SrcOver,
) {
    val frame = sprite.frame(frameIndex)
    drawFrame(
        texture = sprite.texture,
        frame = intArrayOf(frame * sprite.frameWidth, 0, sprite.frameWidth, sprite.frameHeight),
        center = center,
        angle = angle,
        scale = scale,
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = colorFilter,
        blendMode = blendMode,
    )
}

internal fun angleTo(from: Offset, to: Offset): Float =
    Math.toDegrees(atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())).toFloat()

internal fun distance(a: Offset, b: Offset): Float = kotlin.math.sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
