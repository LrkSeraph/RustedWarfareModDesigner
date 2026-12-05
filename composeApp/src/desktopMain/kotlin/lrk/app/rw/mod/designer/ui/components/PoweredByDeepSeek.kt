package lrk.app.rw.mod.designer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.theme.PillShape
import lrk.app.rw.mod.designer.ui.theme.RwmdBrandColors
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.brand_powered_by

/**
 * Minimal brand credit: one dot, one line.
 *
 * The dot breathes slowly; the wordmark keeps a static blue-to-cyan gradient.
 * No orbit, glow field, underline or layout motion, so the mark stays quiet
 * next to the primary actions.
 */
@Composable
fun PoweredByDeepSeek(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "deepseek-credit")
    val pulse by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val blue = if (dark) RwmdBrandColors.deepSeekBlueDark else RwmdBrandColors.deepSeekBlueLight
    val cyan = if (dark) RwmdBrandColors.deepSeekCyanDark else RwmdBrandColors.deepSeekCyanLight
    val brandBrush = Brush.linearGradient(colors = listOf(blue, cyan))

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .alpha(0.5f + 0.5f * pulse)
                .background(brandBrush, PillShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(Res.string.brand_powered_by),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "DeepSeek",
            style = MaterialTheme.typography.labelLarge.copy(brush = brandBrush),
            fontWeight = FontWeight.SemiBold,
        )
    }
}
