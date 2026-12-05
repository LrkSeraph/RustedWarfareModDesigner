package lrk.app.rw.mod.designer.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lrk.app.rw.mod.designer.ui.components.CompactTextField
import lrk.app.rw.mod.designer.ui.theme.Dimens
import lrk.app.rw.mod.designer.ui.theme.codeTextStyle
import lrk.lib.mod_core.TargetVersion
import lrk.lib.mod_core.edit.UnitDocumentEditor
import lrk.lib.mod_core.lint.ProjectResourceIndex
import lrk.lib.mod_core.lint.UnitLintCode
import lrk.lib.mod_core.lint.UnitLintDiagnostic
import lrk.lib.mod_core.lint.UnitPropertyLinter
import lrk.lib.mod_core.model.ModUnitSectionKind
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.UnitAtPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitSection
import org.jetbrains.compose.resources.stringResource
import rustedwarfaremoddesigner.composeapp.generated.resources.Res
import rustedwarfaremoddesigner.composeapp.generated.resources.action_cancel
import rustedwarfaremoddesigner.composeapp.generated.resources.action_confirm
import rustedwarfaremoddesigner.composeapp.generated.resources.add_property
import rustedwarfaremoddesigner.composeapp.generated.resources.add_section
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_property_version
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_resource_audio
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_resource_image
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_type_bool
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_type_color
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_type_int
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_type_number
import rustedwarfaremoddesigner.composeapp.generated.resources.lint_type_price
import rustedwarfaremoddesigner.composeapp.generated.resources.no_properties
import rustedwarfaremoddesigner.composeapp.generated.resources.property_key
import rustedwarfaremoddesigner.composeapp.generated.resources.property_value
import rustedwarfaremoddesigner.composeapp.generated.resources.remove_property
import rustedwarfaremoddesigner.composeapp.generated.resources.remove_section
import rustedwarfaremoddesigner.composeapp.generated.resources.section_argument
import rustedwarfaremoddesigner.composeapp.generated.resources.section_exists
import rustedwarfaremoddesigner.composeapp.generated.resources.section_invalid
import rustedwarfaremoddesigner.composeapp.generated.resources.section_kind
import rustedwarfaremoddesigner.composeapp.generated.resources.section_name
import rustedwarfaremoddesigner.composeapp.generated.resources.unit_editor

@Composable
fun UnitEditorPage(
    unit: UnitAtPath,
    projectPaths: Set<ProjectPath>,
    targetVersion: TargetVersion,
    onDocumentChange: (UnitDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddSection by remember { mutableStateOf(false) }
    val resourceIndex = remember(projectPaths) { ProjectResourceIndex(projectPaths) }
    val lint = remember(unit.document, unit.path, resourceIndex, targetVersion) {
        UnitPropertyLinter.lint(unit.document, unit.path, resourceIndex, targetVersion)
    }
    val diagnostics = remember(lint) { lint.byProperty() }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.PaneHeaderHeight).padding(horizontal = Dimens.PanePadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = unit.displayName.ifBlank { stringResource(Res.string.unit_editor) },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Button(onClick = { showAddSection = true }) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.add_section))
            }
        }
        HorizontalDivider()

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(items = unit.document.sections, key = { it.id }) { section ->
                SectionCard(
                    section = section,
                    document = unit.document,
                    diagnostics = diagnostics,
                    targetVersion = targetVersion,
                    onDocumentChange = onDocumentChange,
                )
            }
        }
    }

    if (showAddSection) {
        AddSectionDialog(
            document = unit.document,
            onDismiss = { showAddSection = false },
            onAdd = { name ->
                onDocumentChange(UnitDocumentEditor.addSection(unit.document, name))
                showAddSection = false
            },
        )
    }
}

@Composable
private fun SectionCard(
    section: UnitSection,
    document: UnitDocument,
    diagnostics: Map<PropertyId, List<UnitLintDiagnostic>>,
    targetVersion: TargetVersion,
    onDocumentChange: (UnitDocument) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(Dimens.SpaceSm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "[${section.name}]",
                    style = MaterialTheme.codeTextStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = section.properties.size.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        onDocumentChange(UnitDocumentEditor.addProperty(document, section.id))
                    },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(Res.string.add_property),
                        modifier = Modifier.size(14.dp),
                    )
                }
                IconButton(
                    onClick = {
                        onDocumentChange(UnitDocumentEditor.removeSection(document, section.id))
                    },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(Res.string.remove_section),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (section.properties.isEmpty()) {
                Text(
                    text = stringResource(Res.string.no_properties),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            } else {
                section.properties.forEach { property ->
                    key(property.id) {
                        val issues = diagnostics[property.id].orEmpty()
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CompactTextField(
                                    value = property.key,
                                    onValueChange = { value ->
                                        onDocumentChange(
                                            UnitDocumentEditor.setPropertyKey(
                                                document,
                                                section.id,
                                                property.id,
                                                value,
                                            ),
                                        )
                                    },
                                    modifier = Modifier.weight(2f),
                                    placeholder = stringResource(Res.string.property_key),
                                )
                                CompactTextField(
                                    value = property.value,
                                    onValueChange = { value ->
                                        onDocumentChange(
                                            UnitDocumentEditor.setPropertyValue(
                                                document,
                                                section.id,
                                                property.id,
                                                value,
                                            ),
                                        )
                                    },
                                    modifier = Modifier.weight(3f),
                                    placeholder = stringResource(Res.string.property_value),
                                    isError = issues.isNotEmpty(),
                                )
                                IconButton(
                                    onClick = {
                                        onDocumentChange(
                                            UnitDocumentEditor.removeProperty(
                                                document,
                                                section.id,
                                                property.id,
                                            ),
                                        )
                                    },
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(Res.string.remove_property),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            issues.forEach { issue ->
                                Text(
                                    text = lintMessage(issue, targetVersion),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 4.dp, top = 1.dp, end = 28.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun lintMessage(diagnostic: UnitLintDiagnostic, targetVersion: TargetVersion): String {
    return when (diagnostic.code) {
        UnitLintCode.TYPE_INT -> stringResource(Res.string.lint_type_int, diagnostic.value)
        UnitLintCode.TYPE_NUMBER -> stringResource(Res.string.lint_type_number, diagnostic.value)
        UnitLintCode.TYPE_BOOL -> stringResource(Res.string.lint_type_bool, diagnostic.value)
        UnitLintCode.TYPE_COLOR -> stringResource(Res.string.lint_type_color, diagnostic.value)
        UnitLintCode.TYPE_PRICE -> stringResource(Res.string.lint_type_price, diagnostic.value)
        UnitLintCode.RESOURCE_IMAGE -> stringResource(Res.string.lint_resource_image, diagnostic.value)
        UnitLintCode.RESOURCE_AUDIO -> stringResource(Res.string.lint_resource_audio, diagnostic.value)
        UnitLintCode.PROPERTY_VERSION -> stringResource(
            Res.string.lint_property_version,
            diagnostic.key,
            diagnostic.requiredVersion.orEmpty(),
            targetVersion.label,
        )
    }
}

@Composable
private fun AddSectionDialog(
    document: UnitDocument,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var kind by remember { mutableStateOf(ModUnitSectionKind.CORE) }
    var argument by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val invalidText = stringResource(Res.string.section_invalid)
    val existsText = stringResource(Res.string.section_exists)

    fun confirm() {
        if (kind.isRepeatable && argument.isBlank()) {
            error = invalidText
            return
        }
        val name = kind.createName(argument)
        if (name == null) {
            error = invalidText
            return
        }
        if (document.sections.any { it.name == name }) {
            error = existsText
            return
        }
        onAdd(name)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.add_section)) },
        confirmButton = {
            Button(onClick = ::confirm) { Text(stringResource(Res.string.action_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(Res.string.section_kind), style = MaterialTheme.typography.labelMedium)
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(kind.sectionNameTemplate ?: kind.name, modifier = Modifier.weight(1f))
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        ModUnitSectionKind.entries
                            .filter {
                                it.namePrefix != null &&
                                    it != ModUnitSectionKind.COMMENT &&
                                    it != ModUnitSectionKind.UNKNOWN
                            }
                            .forEach { candidate ->
                                DropdownMenuItem(
                                    text = { Text(candidate.sectionNameTemplate ?: candidate.name) },
                                    onClick = {
                                        kind = candidate
                                        error = null
                                        expanded = false
                                    },
                                )
                            }
                    }
                }
                if (kind.isRepeatable) {
                    OutlinedTextField(
                        value = argument,
                        onValueChange = { argument = it; error = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.section_argument)) },
                        singleLine = true,
                    )
                }
                Text(
                    text = kind.createName(argument)?.let { "[$it]" }
                        ?: stringResource(Res.string.section_name),
                    style = MaterialTheme.codeTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}
