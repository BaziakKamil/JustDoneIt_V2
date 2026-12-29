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
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.status_reason_delayed_description
import justdoneit.shared.generated.resources.status_reason_delayed_submit
import justdoneit.shared.generated.resources.status_reason_delayed_title
import justdoneit.shared.generated.resources.status_reason_field_label
import justdoneit.shared.generated.resources.status_reason_reopen_description
import justdoneit.shared.generated.resources.status_reason_reopen_submit
import justdoneit.shared.generated.resources.status_reason_reopen_title
import justdoneit.shared.generated.resources.status_reason_resume_description
import justdoneit.shared.generated.resources.status_reason_resume_submit
import justdoneit.shared.generated.resources.status_reason_resume_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.FormModalBottomSheet
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.SheetFooterButtons
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.StatusReasonSheetState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StatusReasonSheet(
    state: StatusReasonSheetState,
    onReasonChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    FormModalBottomSheet(
        isSubmitting = state.isSubmitting,
        onDismiss = onDismiss
    ) {
        StatusReasonSheetContent(
            state = state,
            onReasonChanged = onReasonChanged,
            onSubmit = onSubmit,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun StatusReasonSheetContent(
    state: StatusReasonSheetState,
    onReasonChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val errorText = (state.validationError ?: state.submitError)?.asString()
    val (titleRes, descriptionRes, submitRes) = when (state.action) {
        ProjectStatusAction.MARK_DELAYED -> Triple(
            Res.string.status_reason_delayed_title,
            Res.string.status_reason_delayed_description,
            Res.string.status_reason_delayed_submit
        )
        ProjectStatusAction.RESUME_FROM_DELAYED -> Triple(
            Res.string.status_reason_resume_title,
            Res.string.status_reason_resume_description,
            Res.string.status_reason_resume_submit
        )
        ProjectStatusAction.REOPEN_COMPLETED -> Triple(
            Res.string.status_reason_reopen_title,
            Res.string.status_reason_reopen_description,
            Res.string.status_reason_reopen_submit
        )
    }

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
            text = stringResource(titleRes),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface
        )
        Text(
            text = stringResource(descriptionRes),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = state.reason,
            onValueChange = onReasonChanged,
            label = { Text(stringResource(Res.string.status_reason_field_label)) },
            enabled = !state.isSubmitting,
            minLines = 2,
            maxLines = 4,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        SheetFooterButtons(
            submitLabel = stringResource(submitRes),
            isSubmitting = state.isSubmitting,
            onDismiss = onDismiss,
            onSubmit = onSubmit
        )
    }
}

@PreviewLightDark
@Composable
private fun StatusReasonSheetPreview() {
    JustDoneItTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            StatusReasonSheetContent(
                state = StatusReasonSheetState(
                    isVisible = true,
                    action = ProjectStatusAction.MARK_DELAYED
                ),
                onReasonChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
