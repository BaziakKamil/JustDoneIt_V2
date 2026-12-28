package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.common.PasswordChecklistCard
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordUiState

@Composable
fun ChangePasswordFormCard(
    uiState: ChangePasswordUiState,
    currentPasswordLabel: String,
    submitLabel: String,
    onCurrentPasswordChanged: (String) -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onToggleCurrentPasswordVisibility: () -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    helperText: String? = null,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (helperText != null) {
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }

            PasswordTextField(
                value = uiState.currentPassword,
                onValueChange = onCurrentPasswordChanged,
                label = currentPasswordLabel,
                visible = uiState.isCurrentPasswordVisible,
                onToggleVisibility = onToggleCurrentPasswordVisibility,
                enabled = !uiState.isSubmitting,
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Down) }
            )

            PasswordTextField(
                value = uiState.newPassword,
                onValueChange = onNewPasswordChanged,
                label = "Nowe hasło",
                visible = uiState.isNewPasswordVisible,
                onToggleVisibility = onToggleNewPasswordVisibility,
                enabled = !uiState.isSubmitting,
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Down) }
            )

            PasswordTextField(
                value = uiState.confirmPassword,
                onValueChange = onConfirmPasswordChanged,
                label = "Powtórz nowe hasło",
                visible = uiState.isConfirmPasswordVisible,
                onToggleVisibility = onToggleConfirmPasswordVisibility,
                enabled = !uiState.isSubmitting,
                imeAction = ImeAction.Done,
                onImeAction = {
                    focusManager.clearFocus()
                    if (uiState.canSubmit) onSubmit()
                }
            )

            PasswordChecklistCard(checklist = uiState.checklist)

            if (uiState.errorMessage != null) {
                InlineErrorBanner(message = uiState.errorMessage)
            }

            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit()
                },
                enabled = uiState.canSubmit,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                if (uiState.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary
                    )
                } else {
                    Text(
                        text = submitLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
