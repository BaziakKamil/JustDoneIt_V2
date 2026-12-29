/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.assign_workers_empty
import justdoneit.shared.generated.resources.assign_workers_sheet_title
import justdoneit.shared.generated.resources.assign_workers_submit
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.FormModalBottomSheet
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.SheetFooterButtons
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.AssignWorkersSheetState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun AssignWorkersSheet(
    state: AssignWorkersSheetState,
    onToggleWorker: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    FormModalBottomSheet(
        isSubmitting = state.isSubmitting,
        onDismiss = onDismiss
    ) {
        AssignWorkersSheetContent(
            state = state,
            onToggleWorker = onToggleWorker,
            onSubmit = onSubmit,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun AssignWorkersSheetContent(
    state: AssignWorkersSheetState,
    onToggleWorker: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val errorText = (state.validationError ?: state.submitError)?.asString()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(Res.string.assign_workers_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface
        )

        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        when {
            state.isLoadingMembers -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }

            state.availableMembers.isEmpty() -> Text(
                text = stringResource(Res.string.assign_workers_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            else -> Column(modifier = Modifier.fillMaxWidth()) {
                state.availableMembers.forEachIndexed { index, member ->
                    if (index > 0) {
                        HorizontalDivider(color = colors.outlineVariant)
                    }
                    val isChecked = member.id in state.selectedUserIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(enabled = !state.isSubmitting) {
                                onToggleWorker(member.id)
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = null,
                            enabled = !state.isSubmitting
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.fullName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface
                            )
                            Text(
                                text = member.specialization,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        SheetFooterButtons(
            submitLabel = stringResource(Res.string.assign_workers_submit),
            isSubmitting = state.isSubmitting,
            submitEnabled = !state.isLoadingMembers && state.availableMembers.isNotEmpty(),
            onDismiss = onDismiss,
            onSubmit = onSubmit
        )
    }
}

@PreviewLightDark
@Composable
private fun AssignWorkersSheetPreview() {
    JustDoneItTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AssignWorkersSheetContent(
                state = AssignWorkersSheetState(
                    isVisible = true,
                    availableMembers = listOf(
                        ProjectDetailPreviewFixtures.sampleWorker,
                        ProjectDetailPreviewFixtures.sampleSupervisor
                    ),
                    selectedUserIds = setOf(ProjectDetailPreviewFixtures.sampleWorker.id)
                ),
                onToggleWorker = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
