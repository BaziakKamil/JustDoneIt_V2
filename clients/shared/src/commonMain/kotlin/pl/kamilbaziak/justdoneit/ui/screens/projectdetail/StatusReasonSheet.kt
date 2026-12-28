package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_cancel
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
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.StatusReasonSheetState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusReasonSheet(
    state: StatusReasonSheetState,
    onReasonChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(Res.string.common_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        color = colors.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = stringResource(submitRes),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun StatusReasonSheetLightPreview() {
    JustDoneItTheme(darkTheme = false) {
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

@Preview
@Composable
private fun StatusReasonSheetDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            StatusReasonSheetContent(
                state = StatusReasonSheetState(
                    isVisible = true,
                    action = ProjectStatusAction.REOPEN_COMPLETED
                ),
                onReasonChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
