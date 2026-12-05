package lrk.app.rw.mod.designer.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Material 3 shape scale used by containers, fields, menus and dialogs. */
val RwmdShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** IDE tabs are rounded only on their top edge. */
val TabShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)

/** Dots, status pills and other fully rounded marks. */
val PillShape = CircleShape
