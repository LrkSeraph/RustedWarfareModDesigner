package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.model.DocumentKey
import lrk.app.rw.mod.designer.model.DocumentTab
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.ui.theme.PillShape
import lrk.app.rw.mod.designer.ui.theme.TabShape
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.close_tab

@Composable
fun DocumentTabStrip(
    tabs: List<DocumentTab>,
    activeKey: DocumentKey?,
    onSelect: (DocumentKey) -> Unit,
    onClose: (DocumentKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activeKey, tabs.size) {
        val index = tabs.indexOfFirst { it.key == activeKey }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Box {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().height(Dimens.TabStripHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(tabs, key = { it.key }) { tab ->
                    DocumentTabItem(
                        tab = tab,
                        active = tab.key == activeKey,
                        onSelect = { onSelect(tab.key) },
                        onClose = { onClose(tab.key) },
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun DocumentTabItem(
    tab: DocumentTab,
    active: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val background = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = background,
        shape = TabShape,
        modifier = Modifier
            .padding(start = 2.dp, end = 2.dp, top = Dimens.SpaceXs)
            .height(32.dp)
            .clip(TabShape)
            .clickable(onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProjectFileKindIcon(
                kind = tab.kind,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = tab.title,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(130.dp),
            )
            if (tab.dirty) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, PillShape),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(24.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(Res.string.close_tab),
                    tint = contentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
