package lrk.app.rw.mod.designer.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Shared IDE-shell dimensions and spacing scale.
 *
 * Spacing follows the 4 dp grid; page code should use these tokens for shell
 * chrome and pane rhythm instead of one-off values.
 */
object Dimens {
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp
    val Space2Xl = 32.dp

    val MenuBarHeight = 44.dp
    val TabStripHeight = 38.dp
    val StatusBarHeight = 24.dp
    val PaneHeaderHeight = 48.dp

    val TreeRowHeight = 26.dp
    val TreeIndent = 12.dp
    val PanePadding = 12.dp

    /** Initial/left-bound/right-bound fraction of the file tree pane. */
    const val FileTreeDefaultFraction = 0.27f
    const val FileTreeMinFraction = 0.18f
    const val FileTreeMaxFraction = 0.45f
    val FileTreeMinWidth = 200.dp
    val SplitHandleWidth = 8.dp
    val DialogWidth = 620.dp
    val PropertyFieldHeight = 32.dp
    val PreviewIconSize = 96.dp
}
