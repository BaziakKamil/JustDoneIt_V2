/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.complete_stage_sheet_description
import justdoneit.shared.generated.resources.complete_stage_sheet_title
import justdoneit.shared.generated.resources.complete_stage_submit
import justdoneit.shared.generated.resources.complete_stage_summary_label
import justdoneit.shared.generated.resources.complete_stage_summary_placeholder
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.FormModalBottomSheet
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.SheetFooterButtons
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.CompleteStageSheetState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun CompleteStageSheet(
    state: CompleteStageSheetState,
    onSummaryChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    FormModalBottomSheet(
        isSubmitting = state.isSubmitting,
        onDismiss = onDismiss
    ) {
        CompleteStageSheetContent(
            state = state,
            onSummaryChanged = onSummaryChanged,
            onSubmit = onSubmit,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun CompleteStageSheetContent(
    state: CompleteStageSheetState,
    onSummaryChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val errorText = (state.validationError ?: state.submitError)?.asString()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(Res.string.complete_stage_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface
        )
        Text(
            text = stringResource(Res.string.complete_stage_sheet_description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = state.summary,
            onValueChange = onSummaryChanged,
            label = { Text(stringResource(Res.string.complete_stage_summary_label)) },
            placeholder = { Text(stringResource(Res.string.complete_stage_summary_placeholder)) },
            enabled = !state.isSubmitting,
            minLines = 3,
            maxLines = 6,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(UiTestTags.COMPLETE_STAGE_SUMMARY_FIELD)
        )

        SheetFooterButtons(
            submitLabel = stringResource(Res.string.complete_stage_submit),
            isSubmitting = state.isSubmitting,
            onDismiss = onDismiss,
            onSubmit = onSubmit,
            submitButtonTestTag = UiTestTags.COMPLETE_STAGE_SUBMIT_BUTTON
        )
    }
}

@PreviewLightDark
@Composable
private fun CompleteStageSheetPreview() {
    JustDoneItTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            CompleteStageSheetContent(
                state = CompleteStageSheetState(isVisible = true),
                onSummaryChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
