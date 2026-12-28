package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.stage_section_tools
import justdoneit.shared.generated.resources.stage_tool_add_description
import justdoneit.shared.generated.resources.stage_tool_input_label
import justdoneit.shared.generated.resources.stage_tool_input_placeholder
import justdoneit.shared.generated.resources.stage_tool_remove_description
import justdoneit.shared.generated.resources.stage_tools_empty
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StageToolsCard(
    toolsToBring: List<String>,
    canEditStage: Boolean,
    isMutating: Boolean,
    newToolInput: String,
    toolValidationError: UiText?,
    onNewToolInputChanged: (String) -> Unit,
    onAddToolClick: () -> Unit,
    onRemoveToolClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Construction,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(Res.string.stage_section_tools),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
            }

            if (toolsToBring.isEmpty()) {
                Text(
                    text = stringResource(Res.string.stage_tools_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            } else {
                toolsToBring.forEachIndexed { index, tool ->
                    if (index > 0) {
                        HorizontalDivider(color = colors.outlineVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tool,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        if (canEditStage) {
                            IconButton(
                                onClick = { onRemoveToolClick(index) },
                                enabled = !isMutating,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(
                                        Res.string.stage_tool_remove_description,
                                        tool
                                    ),
                                    tint = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (canEditStage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newToolInput,
                        onValueChange = onNewToolInputChanged,
                        label = { Text(stringResource(Res.string.stage_tool_input_label)) },
                        placeholder = { Text(stringResource(Res.string.stage_tool_input_placeholder)) },
                        singleLine = true,
                        enabled = !isMutating,
                        shape = MaterialTheme.shapes.small,
                        isError = toolValidationError != null,
                        supportingText = toolValidationError?.let { errorText ->
                            { Text(errorText.asString()) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onAddToolClick,
                        enabled = !isMutating,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(Res.string.stage_tool_add_description),
                            tint = colors.primary
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun StageToolsCardLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageToolsCard(
                toolsToBring = ProjectDetailPreviewFixtures.sampleStage.toolsToBring,
                canEditStage = true,
                isMutating = false,
                newToolInput = "",
                toolValidationError = null,
                onNewToolInputChanged = {},
                onAddToolClick = {},
                onRemoveToolClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun StageToolsCardDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageToolsCard(
                toolsToBring = emptyList(),
                canEditStage = false,
                isMutating = false,
                newToolInput = "",
                toolValidationError = null,
                onNewToolInputChanged = {},
                onAddToolClick = {},
                onRemoveToolClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
