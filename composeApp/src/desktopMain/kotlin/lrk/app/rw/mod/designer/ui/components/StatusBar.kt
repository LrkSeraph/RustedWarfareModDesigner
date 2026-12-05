package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.ui.theme.PillShape
import lrk.app.rw.mod.designer.viewmodel.SaveState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.save_failed
import rustedwarfaremoddesigner.composeapp.generated.resources.unit_count
import rustedwarfaremoddesigner.composeapp.generated.resources.saved
import rustedwarfaremoddesigner.composeapp.generated.resources.saving
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatusBar(
    projectPath: String,
    unitCount: Int,
    documentLabel: String?,
    saveState: SaveState,
    modifier: Modifier = Modifier,
) {
    val saveText = when (saveState) {
        SaveState.Idle -> ""
        SaveState.Saving -> stringResource(Res.string.saving)
        is SaveState.Saved -> "${stringResource(Res.string.saved)} ${
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(saveState.atMillis))
        }"

        is SaveState.Failed -> stringResource(Res.string.save_failed)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.StatusBarHeight)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = projectPath,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        documentLabel?.let {
            Spacer(Modifier.width(12.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(16.dp))
        Text(
            text = pluralStringResource(Res.plurals.unit_count, unitCount, unitCount),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (saveText.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        color = if (saveState is SaveState.Failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        shape = PillShape,
                    ),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = saveText,
                style = MaterialTheme.typography.labelSmall,
                color = if (saveState is SaveState.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
