package lrk.app.rw.mod.designer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.doc_empty_open_mod_info
import rustedwarfaremoddesigner.composeapp.generated.resources.doc_empty_open_readme
import rustedwarfaremoddesigner.composeapp.generated.resources.doc_empty_title

@Composable
fun EmptyDocumentPane(
    hasModInfo: Boolean,
    hasReadme: Boolean,
    onOpenModInfo: () -> Unit,
    onOpenReadme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.doc_empty_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (hasModInfo || hasReadme) {
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasModInfo) {
                        Button(onClick = onOpenModInfo) {
                            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.doc_empty_open_mod_info))
                        }
                    }
                    if (hasReadme) {
                        Button(onClick = onOpenReadme) {
                            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.doc_empty_open_readme))
                        }
                    }
                }
            }
        }
    }
}
