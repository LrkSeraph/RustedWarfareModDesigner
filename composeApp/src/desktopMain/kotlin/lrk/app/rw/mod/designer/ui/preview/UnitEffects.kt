package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Deterministic effects layer.
 *
 * Rather than maintaining a mutable particle world, the preview samples the
 * current shot cycle. That makes scrubbing (pause + timeline) exact and keeps
 * the renderer a pure function of `time`.
 */
internal fun DrawScope.drawAttackEffects(
    visual: UnitVisual,
    options: UnitRenderOptions,
    pose: UnitPose,
    bodyRot: Float,
) {
    val target = pose.targetLocal ?: return
    val positions = UnitRenderer.turretPositions(visual, pose, bodyRot)
    val cycle = max(0.15f, visual.shootDelayTicks / 60f)
    val t = ((options.timeSeconds % cycle) + cycle) % cycle
    val firing = visual.turrets.filter {
        it.canAttack(options.targetKind) &&
            (it.projectileKey != null || it.shootFlame != null || it.shootLightColor != null)
    }

    if (visual.melee && firing.isEmpty()) {
        val p = (t / 0.35f).coerceIn(0f, 1f)
        if (t < 0.35f) drawImpact(visual, target, p)
        return
    }

    firing.forEach { turret ->
        val turretPos = positions.getOrElse(turret.index) { Offset.Zero }
        val angle = pose.turretAngles.getOrElse(turret.index) { pose.bodyAngle }
        val ar = Math.toRadians(angle.toDouble())
        val barrel = max(turret.barrelY, if (turret.image != null) 8f else 4f)
        val side = turret.barrelX
        val muzzle = turretPos + Offset(
            (cos(ar) * barrel - sin(ar) * side).toFloat(),
            (sin(ar) * barrel + cos(ar) * side).toFloat(),
        )
        val projectile = turret.projectileKey?.let { visual.projectiles[it] }
        val distance = distance(muzzle, target)
        val speed = (projectile?.speed ?: 5f).coerceAtLeast(0.1f)
        val flight = (distance / (speed * 60f)).coerceIn(0.12f, 0.9f)

        if (turret.shootFlame != null && t < 0.16f) {
            drawMuzzleFlash(visual, muzzle, angle, t)
        }
        if (turret.shootLightColor != null && t < 0.22f && visual.effects.light != null) {
            val p = (t / 0.22f).coerceIn(0f, 1f)
            drawSprite(
                sprite = visual.effects.light,
                frameIndex = 0,
                center = muzzle,
                angle = 0f,
                scale = 0.28f + p * 0.42f,
                alpha = (1f - p) * 0.75f,
                colorFilter = ColorFilter.tint(
                    Color(turret.shootLightColor),
                    BlendMode.SrcIn,
                ),
                blendMode = BlendMode.Plus,
            )
        }
        if (projectile?.instant == true) {
            val beamDuration = (projectile.life / 60f).coerceIn(0.08f, 0.22f)
            val impactDuration = 0.45f
            if (t < impactDuration) {
                val beam = projectile.laserEffect ||
                    projectile.color != null ||
                    turret.shootLightColor != null
                if (beam && t < beamDuration) {
                    drawBeam(
                        muzzle = muzzle,
                        target = target,
                        color = Color(projectile.color ?: turret.shootLightColor ?: 0xFF7FE7FF.toInt()),
                        progress = (t / beamDuration).coerceIn(0f, 1f),
                    )
                }
                drawImpact(visual, target, (t / impactDuration).coerceIn(0f, 1f))
            }
            return@forEach
        }
        if (projectile != null && t < flight) {
            val p = t / flight
            val position = Offset(
                muzzle.x + (target.x - muzzle.x) * p,
                muzzle.y + (target.y - muzzle.y) * p,
            )
            drawProjectile(visual, projectile, position, angleTo(muzzle, target) + 90f)
            if (visual.effects.smoke != null && p > 0.12f) {
                drawSprite(
                    sprite = visual.effects.smoke,
                    frameIndex = (p * 6f).toInt(),
                    center = position,
                    angle = 0f,
                    scale = 0.55f,
                    alpha = 0.25f * (1f - p),
                )
            }
        }
        if (projectile != null && t in flight..(flight + 0.55f)) {
            val p = ((t - flight) / 0.55f).coerceIn(0f, 1f)
            drawImpact(visual, target, p)
        }
    }
}

private fun DrawScope.drawBeam(
    muzzle: Offset,
    target: Offset,
    color: Color,
    progress: Float,
) {
    val alpha = (1f - progress).coerceIn(0f, 1f)
    drawLine(
        color = color.copy(alpha = 0.18f * alpha),
        start = muzzle,
        end = target,
        strokeWidth = 7f,
        blendMode = BlendMode.Plus,
    )
    drawLine(
        color = color.copy(alpha = 0.85f * alpha),
        start = muzzle,
        end = target,
        strokeWidth = 1.8f,
        blendMode = BlendMode.Plus,
    )
    drawCircle(
        color = color.copy(alpha = 0.35f * alpha),
        radius = 3.5f,
        center = muzzle,
        blendMode = BlendMode.Plus,
    )
}

private fun DrawScope.drawMuzzleFlash(
    visual: UnitVisual,
    muzzle: Offset,
    angle: Float,
    t: Float,
) {
    val p = (t / 0.16f).coerceIn(0f, 1f)
    val flame = visual.effects.flame ?: return
    drawSprite(
        sprite = flame,
        frameIndex = (p * (flame.frames - 1)).toInt(),
        center = muzzle,
        angle = angle + 90f,
        scale = 0.8f + p * 0.5f,
        alpha = 1f - p * 0.7f,
    )
}

private fun DrawScope.drawProjectile(
    visual: UnitVisual,
    projectile: ProjectileVisual?,
    position: Offset,
    angle: Float,
) {
    // The kit stores a compact 12-frame projectile strip.
    val sprite = visual.effects.projectile ?: return
    drawSprite(
        sprite = sprite,
        frameIndex = projectile?.frame ?: 0,
        center = position,
        angle = angle,
        scale = (projectile?.drawSize ?: 1f).coerceIn(0.4f, 2.5f) * 0.65f,
        alpha = 0.95f,
    )
}

private fun DrawScope.drawImpact(visual: UnitVisual, target: Offset, p: Float) {
    visual.effects.explosion?.let { explosion ->
        drawSprite(
            sprite = explosion,
            frameIndex = (p * (explosion.frames - 1)).toInt(),
            center = target,
            angle = 0f,
            scale = 0.35f + p * 0.62f,
            alpha = (1f - p).coerceIn(0f, 1f),
        )
    }
    visual.effects.shockwave?.let { shockwave ->
        drawSprite(
            sprite = shockwave,
            frameIndex = 0,
            center = target,
            angle = 0f,
            scale = 0.3f + p * 0.95f,
            alpha = (1f - p) * 0.35f,
            blendMode = BlendMode.Plus,
        )
    }
    visual.effects.light?.let { light ->
        drawSprite(
            sprite = light,
            frameIndex = 0,
            center = target,
            angle = 0f,
            scale = 0.38f + p * 0.45f,
            alpha = (1f - p) * 0.6f,
            colorFilter = ColorFilter.tint(Color(0xFFFFD080), BlendMode.SrcIn),
            blendMode = BlendMode.Plus,
        )
    }
}

internal fun DrawScope.drawDust(
    visual: UnitVisual,
    options: UnitRenderOptions,
    pose: UnitPose,
    bodyRot: Float,
    under: Boolean,
) {
    if (!under) return
    val dust = visual.effects.dust ?: return
    val rad = Math.toRadians(bodyRot.toDouble())
    val backX = -cos(rad).toFloat()
    val backY = -sin(rad).toFloat()
    val phase = (options.timeSeconds * 4f) % 1f
    for (i in 0 until 3) {
        val p = (phase + i / 3f) % 1f
        val spread = (i - 1) * 7f
        val position = Offset(
            backX * (18f + p * 28f) + -backY * spread,
            backY * (18f + p * 28f) + backX * spread - pose.altitude * 0.15f,
        )
        drawSprite(
            sprite = dust,
            frameIndex = (p * dust.frames).toInt(),
            center = position,
            angle = bodyRot,
            scale = 0.45f + p * 0.55f,
            alpha = (1f - p) * 0.35f,
        )
    }
}
