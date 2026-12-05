package lrk.app.rw.mod.designer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/**
 * Static Material 3 color schemes generated from the project seeds.
 *
 * The seed-to-role mapping and generation method are documented in
 * `docs/design/UI/Theme.md`. Light and dark schemes carry the same semantic
 * roles, including the fixed accent roles, so components never fall back to
 * the Material baseline purple.
 */
private val LightColorScheme = lightColorScheme(
    primary = RwmdLightColors.primary,
    onPrimary = RwmdLightColors.onPrimary,
    primaryContainer = RwmdLightColors.primaryContainer,
    onPrimaryContainer = RwmdLightColors.onPrimaryContainer,
    inversePrimary = RwmdLightColors.inversePrimary,
    secondary = RwmdLightColors.secondary,
    onSecondary = RwmdLightColors.onSecondary,
    secondaryContainer = RwmdLightColors.secondaryContainer,
    onSecondaryContainer = RwmdLightColors.onSecondaryContainer,
    tertiary = RwmdLightColors.tertiary,
    onTertiary = RwmdLightColors.onTertiary,
    tertiaryContainer = RwmdLightColors.tertiaryContainer,
    onTertiaryContainer = RwmdLightColors.onTertiaryContainer,
    background = RwmdLightColors.background,
    onBackground = RwmdLightColors.onBackground,
    surface = RwmdLightColors.surface,
    onSurface = RwmdLightColors.onSurface,
    surfaceVariant = RwmdLightColors.surfaceVariant,
    onSurfaceVariant = RwmdLightColors.onSurfaceVariant,
    surfaceTint = RwmdLightColors.surfaceTint,
    inverseSurface = RwmdLightColors.inverseSurface,
    inverseOnSurface = RwmdLightColors.inverseOnSurface,
    error = RwmdLightColors.error,
    onError = RwmdLightColors.onError,
    errorContainer = RwmdLightColors.errorContainer,
    onErrorContainer = RwmdLightColors.onErrorContainer,
    outline = RwmdLightColors.outline,
    outlineVariant = RwmdLightColors.outlineVariant,
    scrim = RwmdLightColors.scrim,
    surfaceBright = RwmdLightColors.surfaceBright,
    surfaceContainer = RwmdLightColors.surfaceContainer,
    surfaceContainerHigh = RwmdLightColors.surfaceContainerHigh,
    surfaceContainerHighest = RwmdLightColors.surfaceContainerHighest,
    surfaceContainerLow = RwmdLightColors.surfaceContainerLow,
    surfaceContainerLowest = RwmdLightColors.surfaceContainerLowest,
    surfaceDim = RwmdLightColors.surfaceDim,
    primaryFixed = RwmdLightColors.primaryFixed,
    primaryFixedDim = RwmdLightColors.primaryFixedDim,
    onPrimaryFixed = RwmdLightColors.onPrimaryFixed,
    onPrimaryFixedVariant = RwmdLightColors.onPrimaryFixedVariant,
    secondaryFixed = RwmdLightColors.secondaryFixed,
    secondaryFixedDim = RwmdLightColors.secondaryFixedDim,
    onSecondaryFixed = RwmdLightColors.onSecondaryFixed,
    onSecondaryFixedVariant = RwmdLightColors.onSecondaryFixedVariant,
    tertiaryFixed = RwmdLightColors.tertiaryFixed,
    tertiaryFixedDim = RwmdLightColors.tertiaryFixedDim,
    onTertiaryFixed = RwmdLightColors.onTertiaryFixed,
    onTertiaryFixedVariant = RwmdLightColors.onTertiaryFixedVariant,
)

private val DarkColorScheme = darkColorScheme(
    primary = RwmdDarkColors.primary,
    onPrimary = RwmdDarkColors.onPrimary,
    primaryContainer = RwmdDarkColors.primaryContainer,
    onPrimaryContainer = RwmdDarkColors.onPrimaryContainer,
    inversePrimary = RwmdDarkColors.inversePrimary,
    secondary = RwmdDarkColors.secondary,
    onSecondary = RwmdDarkColors.onSecondary,
    secondaryContainer = RwmdDarkColors.secondaryContainer,
    onSecondaryContainer = RwmdDarkColors.onSecondaryContainer,
    tertiary = RwmdDarkColors.tertiary,
    onTertiary = RwmdDarkColors.onTertiary,
    tertiaryContainer = RwmdDarkColors.tertiaryContainer,
    onTertiaryContainer = RwmdDarkColors.onTertiaryContainer,
    background = RwmdDarkColors.background,
    onBackground = RwmdDarkColors.onBackground,
    surface = RwmdDarkColors.surface,
    onSurface = RwmdDarkColors.onSurface,
    surfaceVariant = RwmdDarkColors.surfaceVariant,
    onSurfaceVariant = RwmdDarkColors.onSurfaceVariant,
    surfaceTint = RwmdDarkColors.surfaceTint,
    inverseSurface = RwmdDarkColors.inverseSurface,
    inverseOnSurface = RwmdDarkColors.inverseOnSurface,
    error = RwmdDarkColors.error,
    onError = RwmdDarkColors.onError,
    errorContainer = RwmdDarkColors.errorContainer,
    onErrorContainer = RwmdDarkColors.onErrorContainer,
    outline = RwmdDarkColors.outline,
    outlineVariant = RwmdDarkColors.outlineVariant,
    scrim = RwmdDarkColors.scrim,
    surfaceBright = RwmdDarkColors.surfaceBright,
    surfaceContainer = RwmdDarkColors.surfaceContainer,
    surfaceContainerHigh = RwmdDarkColors.surfaceContainerHigh,
    surfaceContainerHighest = RwmdDarkColors.surfaceContainerHighest,
    surfaceContainerLow = RwmdDarkColors.surfaceContainerLow,
    surfaceContainerLowest = RwmdDarkColors.surfaceContainerLowest,
    surfaceDim = RwmdDarkColors.surfaceDim,
    primaryFixed = RwmdDarkColors.primaryFixed,
    primaryFixedDim = RwmdDarkColors.primaryFixedDim,
    onPrimaryFixed = RwmdDarkColors.onPrimaryFixed,
    onPrimaryFixedVariant = RwmdDarkColors.onPrimaryFixedVariant,
    secondaryFixed = RwmdDarkColors.secondaryFixed,
    secondaryFixedDim = RwmdDarkColors.secondaryFixedDim,
    onSecondaryFixed = RwmdDarkColors.onSecondaryFixed,
    onSecondaryFixedVariant = RwmdDarkColors.onSecondaryFixedVariant,
    tertiaryFixed = RwmdDarkColors.tertiaryFixed,
    tertiaryFixedDim = RwmdDarkColors.tertiaryFixedDim,
    onTertiaryFixed = RwmdDarkColors.onTertiaryFixed,
    onTertiaryFixedVariant = RwmdDarkColors.onTertiaryFixedVariant,
)

/**
 * Monospace style for INI/JSON keys, paths, UUIDs and raw text. Keeping this
 * accessor in the theme prevents individual pages from inventing their own
 * code typography.
 */
val MaterialTheme.codeTextStyle: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

/** Monospace body style for the full-document text editor. */
val MaterialTheme.codeBodyTextStyle: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)

/**
 * Applies the complete Material 3 theme: color scheme, 15-role type scale,
 * shape scale and the standard motion scheme. Pages must read colors,
 * typography and shapes from this theme rather than declaring literals.
 */
@Composable
fun AppTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = RwmdTypography,
        shapes = RwmdShapes,
        motionScheme = MotionScheme.standard(),
        content = content,
    )
}
