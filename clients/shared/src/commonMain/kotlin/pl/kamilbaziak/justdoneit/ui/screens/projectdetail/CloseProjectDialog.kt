package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.close_project_dialog_confirm
import justdoneit.shared.generated.resources.close_project_dialog_reason_label
import justdoneit.shared.generated.resources.close_project_dialog_reason_placeholder
import justdoneit.shared.generated.resources.close_project_dialog_title
import justdoneit.shared.generated.resources.close_project_dialog_warning
import justdoneit.shared.generated.resources.common_cancel
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.CloseProjectDialogState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

/**
 * Confirmation M3 `AlertDialog` for the irreversible `CLOSED` state transition requiring
 * a non-blank `closureReason`.
 */
@Composable
fun CloseProjectDialog(
    state: CloseProjectDialogState,
    onReasonChanged: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val colors = MaterialTheme.colorScheme
    val errorText = (state.validationError ?: state.submitError)?.asString()

    AlertDialog(
        onDismissRequest = {
            if (!state.isSubmitting) onDismiss()
        },
        containerColor = colors.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.error
            )
        },
        title = {
            Text(
                text = stringResource(Res.string.close_project_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface
            )
        },
        text = {
            CloseProjectDialogBody(
                closureReason = state.closureReason,
                errorText = errorText,
                isSubmitting = state.isSubmitting,
                onReasonChanged = onReasonChanged
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(Res.string.common_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.error,
                    contentColor = colors.onError
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        color = colors.onError,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = stringResource(Res.string.close_project_dialog_confirm),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    )
}

@Composable
private fun CloseProjectDialogBody(
    closureReason: String,
    errorText: String?,
    isSubmitting: Boolean,
    onReasonChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(Res.string.close_project_dialog_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = closureReason,
            onValueChange = onReasonChanged,
            label = { Text(stringResource(Res.string.close_project_dialog_reason_label)) },
            placeholder = { Text(stringResource(Res.string.close_project_dialog_reason_placeholder)) },
            enabled = !isSubmitting,
            minLines = 2,
            maxLines = 4,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Preview
@Composable
private fun CloseProjectDialogLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                CloseProjectDialogBody(
                    closureReason = "Odbiór końcowy bez uwag.",
                    errorText = null,
                    isSubmitting = false,
                    onReasonChanged = {}
                )
            }
        }
    }
}

@Preview
@Composable
private fun CloseProjectDialogDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                CloseProjectDialogBody(
                    closureReason = "",
                    errorText = "Podaj powód zamknięcia projektu.",
                    isSubmitting = false,
                    onReasonChanged = {}
                )
            }
        }
    }
}
