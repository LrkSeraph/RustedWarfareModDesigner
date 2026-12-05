package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.ui.theme.codeTextStyle

/**
 * Dense single-line editor used by the property grid.
 *
 * Material's [androidx.compose.material3.OutlinedTextField] reserves 56 dp for
 * the floating label and the minimum touch target, which makes a table of
 * key/value rows very sparse. This field keeps only the visual contract of an
 * outlined field: a 1 dp border, a focus ring and a placeholder. The row height
 * is therefore driven by [Dimens.PropertyFieldHeight] rather than the Material
 * text-field defaults.
 *
 * The controlled String overload is deprecated in favour of `TextFieldState`,
 * but staying value/onValueChange keeps the unit document the single source of
 * truth for the grid. Migrating this component should be a deliberate change.
 */
@Suppress("DEPRECATION")
@Composable
fun CompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isError: Boolean = false,
    textStyle: TextStyle = MaterialTheme.codeTextStyle,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val contentColor = MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.extraSmall

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(Dimens.PropertyFieldHeight),
        singleLine = true,
        textStyle = textStyle.copy(color = contentColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface, shape)
                    .border(1.dp, borderColor, shape)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                innerTextField()
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}
