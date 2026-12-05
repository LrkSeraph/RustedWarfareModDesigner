package lrk.app.rw.mod.designer.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * Material 3 static palette generated with the official Material Color Utilities
 * (material-color-utilities 0.4.0, SchemeTonalSpot, standard contrast).
 *
 * Seeds:
 *   primary   #097109  green
 *   secondary #545454  gray 900
 *   tertiary  #747474  gray 500
 *   neutral   #595959  gray 700
 *   neutralVariant #747474 gray 500
 *
 * The generated roles are checked in so the desktop application has no runtime
 * dependency on the color generator. See docs/design/UI/Theme.md for the mapping.
 */
internal object RwmdSeeds {
    val green = Color(0xFF097109)
    val gray900 = Color(0xFF545454)
    val gray700 = Color(0xFF595959)
    val gray500 = Color(0xFF747474)
}

/**
 * Brand accent for the external "Powered by DeepSeek" credit.
 *
 * This is intentionally outside the Material seed palette: the credit keeps
 * DeepSeek's blue-cyan identity instead of pretending to be a semantic M3 role.
 * The light/dark variants are picked by [lrk.app.rw.mod.designer.ui.components.PoweredByDeepSeek]
 * from the current surface luminance so the text keeps a readable contrast.
 */
object RwmdBrandColors {
    val deepSeekBlueLight = Color(0xFF3B55D9)
    val deepSeekBlueDark = Color(0xFFAFC0FF)
    val deepSeekCyanLight = Color(0xFF007D99)
    val deepSeekCyanDark = Color(0xFF7AE7FF)
    val deepSeekGlow = Color(0xFF6B7FFF)
}

internal object RwmdLightColors {
    val primary = Color(0xFF036E05)
    val onPrimary = Color(0xFFFFFFFF)
    val primaryContainer = Color(0xFF99F985)
    val onPrimaryContainer = Color(0xFF005302)
    val inversePrimary = Color(0xFF7DDC6C)
    val secondary = Color(0xFF5E5E5E)
    val onSecondary = Color(0xFFFFFFFF)
    val secondaryContainer = Color(0xFFE4E2E2)
    val onSecondaryContainer = Color(0xFF474747)
    val tertiary = Color(0xFF5E5E5E)
    val onTertiary = Color(0xFFFFFFFF)
    val tertiaryContainer = Color(0xFFE3E2E2)
    val onTertiaryContainer = Color(0xFF464747)
    val background = Color(0xFFFBF9F8)
    val onBackground = Color(0xFF1B1C1C)
    val surface = Color(0xFFFBF9F8)
    val onSurface = Color(0xFF1B1C1C)
    val surfaceVariant = Color(0xFFE3E2E2)
    val onSurfaceVariant = Color(0xFF464747)
    val surfaceTint = Color(0xFF036E05)
    val inverseSurface = Color(0xFF303030)
    val inverseOnSurface = Color(0xFFF2F0F0)
    val error = Color(0xFFB4271F)
    val onError = Color(0xFFFFFFFF)
    val errorContainer = Color(0xFFFFDAD5)
    val onErrorContainer = Color(0xFF910809)
    val outline = Color(0xFF777777)
    val outlineVariant = Color(0xFFC7C6C6)
    val scrim = Color(0xFF000000)
    val surfaceBright = Color(0xFFFBF9F8)
    val surfaceContainer = Color(0xFFEFEDED)
    val surfaceContainerHigh = Color(0xFFEAE8E7)
    val surfaceContainerHighest = Color(0xFFE4E2E2)
    val surfaceContainerLow = Color(0xFFF5F3F3)
    val surfaceContainerLowest = Color(0xFFFFFFFF)
    val surfaceDim = Color(0xFFDBDAD9)
    val primaryFixed = Color(0xFF99F985)
    val primaryFixedDim = Color(0xFF7DDC6C)
    val onPrimaryFixed = Color(0xFF002200)
    val onPrimaryFixedVariant = Color(0xFF005302)
    val secondaryFixed = Color(0xFFE4E2E2)
    val secondaryFixedDim = Color(0xFFC8C6C6)
    val onSecondaryFixed = Color(0xFF1B1C1C)
    val onSecondaryFixedVariant = Color(0xFF474747)
    val tertiaryFixed = Color(0xFFE3E2E2)
    val tertiaryFixedDim = Color(0xFFC7C6C6)
    val onTertiaryFixed = Color(0xFF1B1C1C)
    val onTertiaryFixedVariant = Color(0xFF464747)
}

internal object RwmdDarkColors {
    val primary = Color(0xFF7DDC6C)
    val onPrimary = Color(0xFF003A01)
    val primaryContainer = Color(0xFF005302)
    val onPrimaryContainer = Color(0xFF99F985)
    val inversePrimary = Color(0xFF036E05)
    val secondary = Color(0xFFC8C6C6)
    val onSecondary = Color(0xFF303030)
    val secondaryContainer = Color(0xFF474747)
    val onSecondaryContainer = Color(0xFFE4E2E2)
    val tertiary = Color(0xFFC7C6C6)
    val onTertiary = Color(0xFF303031)
    val tertiaryContainer = Color(0xFF464747)
    val onTertiaryContainer = Color(0xFFE3E2E2)
    val background = Color(0xFF131314)
    val onBackground = Color(0xFFE4E2E2)
    val surface = Color(0xFF131314)
    val onSurface = Color(0xFFE4E2E2)
    val surfaceVariant = Color(0xFF464747)
    val onSurfaceVariant = Color(0xFFC7C6C6)
    val surfaceTint = Color(0xFF7DDC6C)
    val inverseSurface = Color(0xFFE4E2E2)
    val inverseOnSurface = Color(0xFF303030)
    val error = Color(0xFFFFB4AA)
    val onError = Color(0xFF690003)
    val errorContainer = Color(0xFF910809)
    val onErrorContainer = Color(0xFFFFDAD5)
    val outline = Color(0xFF919090)
    val outlineVariant = Color(0xFF464747)
    val scrim = Color(0xFF000000)
    val surfaceBright = Color(0xFF393939)
    val surfaceContainer = Color(0xFF1F2020)
    val surfaceContainerHigh = Color(0xFF292A2A)
    val surfaceContainerHighest = Color(0xFF343535)
    val surfaceContainerLow = Color(0xFF1B1C1C)
    val surfaceContainerLowest = Color(0xFF0D0E0E)
    val surfaceDim = Color(0xFF131314)
    val primaryFixed = Color(0xFF99F985)
    val primaryFixedDim = Color(0xFF7DDC6C)
    val onPrimaryFixed = Color(0xFF002200)
    val onPrimaryFixedVariant = Color(0xFF005302)
    val secondaryFixed = Color(0xFFE4E2E2)
    val secondaryFixedDim = Color(0xFFC8C6C6)
    val onSecondaryFixed = Color(0xFF1B1C1C)
    val onSecondaryFixedVariant = Color(0xFF474747)
    val tertiaryFixed = Color(0xFFE3E2E2)
    val tertiaryFixedDim = Color(0xFFC7C6C6)
    val onTertiaryFixed = Color(0xFF1B1C1C)
    val onTertiaryFixedVariant = Color(0xFF464747)
}
