/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.create_user_full_name_label
import justdoneit.shared.generated.resources.create_user_specialization_label
import justdoneit.shared.generated.resources.edit_user_active_label
import justdoneit.shared.generated.resources.edit_user_deactivate_hint
import justdoneit.shared.generated.resources.edit_user_email_label
import justdoneit.shared.generated.resources.edit_user_phone_label
import justdoneit.shared.generated.resources.edit_user_self_warning
import justdoneit.shared.generated.resources.edit_user_sheet_title
import justdoneit.shared.generated.resources.edit_user_submit
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.FormModalBottomSheet
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.components.SheetFooterButtons
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.EditUserFormState

@Composable
fun EditUserSheet(
    state: EditUserFormState,
    onDismiss: () -> Unit,
    onFullNameChanged: (String) -> Unit,
    onSpecializationChanged: (String) -> Unit,
    onRoleSelected: (UserRole) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onActiveChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit
) {
    if (!state.isVisible) return

    FormModalBottomSheet(
        isSubmitting = state.isSubmitting,
        onDismiss = onDismiss
    ) {
        EditUserSheetContent(
            state = state,
            onDismiss = onDismiss,
            onFullNameChanged = onFullNameChanged,
            onSpecializationChanged = onSpecializationChanged,
            onRoleSelected = onRoleSelected,
            onEmailChanged = onEmailChanged,
            onPhoneChanged = onPhoneChanged,
            onActiveChanged = onActiveChanged,
            onSubmit = onSubmit
        )
    }
}

@Composable
internal fun EditUserSheetContent(
    state: EditUserFormState,
    onDismiss: () -> Unit,
    onFullNameChanged: (String) -> Unit,
    onSpecializationChanged: (String) -> Unit,
    onRoleSelected: (UserRole) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onActiveChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit
) {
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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(Res.string.edit_user_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "@${state.username}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (state.isSelf) {
            InlineInfoBanner(
                message = stringResource(Res.string.edit_user_self_warning)
            )
        }

        val errorText = (state.validationError ?: state.submitError)?.asString()
        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = state.fullName,
            onValueChange = onFullNameChanged,
            label = { Text(stringResource(Res.string.create_user_full_name_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.specialization,
            onValueChange = onSpecializationChanged,
            label = { Text(stringResource(Res.string.create_user_specialization_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        RoleSelectorRow(
            selectedRole = state.role,
            enabled = !state.isSubmitting && !state.isSelf,
            onRoleSelected = onRoleSelected
        )

        OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChanged,
            label = { Text(stringResource(Res.string.edit_user_email_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.phone,
            onValueChange = onPhoneChanged,
            label = { Text(stringResource(Res.string.edit_user_phone_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.edit_user_active_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(Res.string.edit_user_deactivate_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = state.isActive,
                onCheckedChange = onActiveChanged,
                enabled = !state.isSubmitting && !state.isSelf
            )
        }

        SheetFooterButtons(
            submitLabel = stringResource(Res.string.edit_user_submit),
            isSubmitting = state.isSubmitting,
            onDismiss = onDismiss,
            onSubmit = onSubmit
        )
    }
}

@PreviewLightDark
@Composable
private fun EditUserSheetPreview() {
    JustDoneItTheme {
        Surface {
            EditUserSheetContent(
                state = EditUserFormState(
                    isVisible = true,
                    username = "t.nowak",
                    fullName = "Tomasz Nowak",
                    specialization = "glazurnik"
                ),
                onDismiss = {},
                onFullNameChanged = {},
                onSpecializationChanged = {},
                onRoleSelected = {},
                onEmailChanged = {},
                onPhoneChanged = {},
                onActiveChanged = {},
                onSubmit = {}
            )
        }
    }
}
