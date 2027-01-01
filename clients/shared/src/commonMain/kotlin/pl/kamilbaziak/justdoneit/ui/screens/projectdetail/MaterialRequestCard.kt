/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.materials_action_mark_prepared
import justdoneit.shared.generated.resources.materials_action_mark_resolved
import justdoneit.shared.generated.resources.materials_reported_by
import justdoneit.shared.generated.resources.materials_resolved_by
import justdoneit.shared.generated.resources.project_detail_unknown_person
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.components.MaterialStatusPill
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun MaterialRequestCard(
    request: MaterialRequest,
    allowedTransitions: List<MaterialRequestStatus>,
    isMutating: Boolean,
    onStatusSelected: (MaterialRequestStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val unknownPerson = stringResource(Res.string.project_detail_unknown_person)
    val reporterName = request.requestedByFullName?.takeIf { it.isNotBlank() } ?: unknownPerson
    val createdTimestamp = formatIsoTimestampToPolish(request.createdAt)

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = request.itemName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                MaterialStatusPill(status = request.status)
            }

            if (!request.quantityNote.isNullOrBlank()) {
                Text(
                    text = request.quantityNote,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface
                )
            }

            Text(
                text = stringResource(
                    Res.string.materials_reported_by,
                    reporterName,
                    createdTimestamp
                ),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = colors.onSurfaceVariant
            )

            if (request.resolvedAt != null) {
                val resolverName = request.resolvedByFullName?.takeIf { it.isNotBlank() } ?: unknownPerson
                Text(
                    text = stringResource(
                        Res.string.materials_resolved_by,
                        resolverName,
                        formatIsoTimestampToPolish(request.resolvedAt)
                    ),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = JustDoneItTheme.extendedColors.materialResolved.content
                )
            }

            if (allowedTransitions.isNotEmpty()) {
                HorizontalDivider(
                    color = colors.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allowedTransitions.forEach { target ->
                        if (target == MaterialRequestStatus.PREPARED) {
                            OutlinedButton(
                                onClick = { onStatusSelected(target) },
                                enabled = !isMutating,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(UiTestTags.MATERIAL_ACTION_PREPARED)
                            ) {
                                Text(
                                    text = stringResource(Res.string.materials_action_mark_prepared),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        } else if (target == MaterialRequestStatus.RESOLVED) {
                            Button(
                                onClick = { onStatusSelected(target) },
                                enabled = !isMutating,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(UiTestTags.MATERIAL_ACTION_RESOLVED)
                            ) {
                                Text(
                                    text = stringResource(Res.string.materials_action_mark_resolved),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun MaterialRequestCardPreview() {
    JustDoneItTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            MaterialRequestCard(
                request = ProjectDetailPreviewFixtures.sampleMaterialRequest,
                allowedTransitions = listOf(
                    MaterialRequestStatus.PREPARED,
                    MaterialRequestStatus.RESOLVED
                ),
                isMutating = false,
                onStatusSelected = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
