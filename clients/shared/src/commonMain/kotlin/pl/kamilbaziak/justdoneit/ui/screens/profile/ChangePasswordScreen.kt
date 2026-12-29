/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.change_password_current_label
import justdoneit.shared.generated.resources.change_password_description
import justdoneit.shared.generated.resources.change_password_submit
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.components.ChangePasswordFormCard
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordUiState

@Composable
fun ChangePasswordScreen(
    uiState: ChangePasswordUiState,
    onCurrentPasswordChanged: (String) -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onToggleCurrentPasswordVisibility: () -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ChangePasswordFormCard(
                uiState = uiState,
                currentPasswordLabel = stringResource(Res.string.change_password_current_label),
                submitLabel = stringResource(Res.string.change_password_submit),
                helperText = stringResource(Res.string.change_password_description),
                onCurrentPasswordChanged = onCurrentPasswordChanged,
                onNewPasswordChanged = onNewPasswordChanged,
                onConfirmPasswordChanged = onConfirmPasswordChanged,
                onToggleCurrentPasswordVisibility = onToggleCurrentPasswordVisibility,
                onToggleNewPasswordVisibility = onToggleNewPasswordVisibility,
                onToggleConfirmPasswordVisibility = onToggleConfirmPasswordVisibility,
                onSubmit = onSubmit
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ChangePasswordScreenPreview() {
    JustDoneItTheme {
        Surface {
            ChangePasswordScreen(
                uiState = ChangePasswordUiState(),
                onCurrentPasswordChanged = {},
                onNewPasswordChanged = {},
                onConfirmPasswordChanged = {},
                onToggleCurrentPasswordVisibility = {},
                onToggleNewPasswordVisibility = {},
                onToggleConfirmPasswordVisibility = {},
                onSubmit = {}
            )
        }
    }
}
