/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.change_password_confirm_label
import justdoneit.shared.generated.resources.change_password_new_label
import justdoneit.shared.generated.resources.common_back
import justdoneit.shared.generated.resources.confirm_reset_code_label
import justdoneit.shared.generated.resources.confirm_reset_code_placeholder
import justdoneit.shared.generated.resources.confirm_reset_step_description
import justdoneit.shared.generated.resources.confirm_reset_step_title
import justdoneit.shared.generated.resources.confirm_reset_submit
import justdoneit.shared.generated.resources.confirm_reset_title
import justdoneit.shared.generated.resources.forgot_password_identifier_label
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.CompanySlugTextField
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.PasswordChecklistCard
import pl.kamilbaziak.justdoneit.ui.components.PasswordTextField
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmPasswordResetScreen(
    uiState: PasswordRecoveryUiState,
    onCompanySlugChanged: (String) -> Unit,
    onIdentifierChanged: (String) -> Unit,
    onResetCodeChanged: (String) -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmitConfirm: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.confirm_reset_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.common_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.confirm_reset_step_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(Res.string.confirm_reset_step_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )

                        CompanySlugTextField(
                            value = uiState.companySlug,
                            onValueChange = onCompanySlugChanged,
                            enabled = !uiState.isConfirmingReset,
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        )

                        OutlinedTextField(
                            value = uiState.identifier,
                            onValueChange = onIdentifierChanged,
                            label = { Text(stringResource(Res.string.forgot_password_identifier_label)) },
                            singleLine = true,
                            enabled = !uiState.isConfirmingReset,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = uiState.resetCode,
                            onValueChange = onResetCodeChanged,
                            label = { Text(stringResource(Res.string.confirm_reset_code_label)) },
                            placeholder = {
                                Text(stringResource(Res.string.confirm_reset_code_placeholder))
                            },
                            singleLine = true,
                            enabled = !uiState.isConfirmingReset,
                            textStyle = MaterialTheme.typography.titleMedium.tabular(),
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        PasswordTextField(
                            value = uiState.newPassword,
                            onValueChange = onNewPasswordChanged,
                            label = stringResource(Res.string.change_password_new_label),
                            visible = uiState.isNewPasswordVisible,
                            onToggleVisibility = onToggleNewPasswordVisibility,
                            enabled = !uiState.isConfirmingReset,
                            onImeAction = { focusManager.moveFocus(FocusDirection.Down) }
                        )

                        PasswordTextField(
                            value = uiState.confirmPassword,
                            onValueChange = onConfirmPasswordChanged,
                            label = stringResource(Res.string.change_password_confirm_label),
                            visible = uiState.isConfirmPasswordVisible,
                            onToggleVisibility = onToggleConfirmPasswordVisibility,
                            enabled = !uiState.isConfirmingReset,
                            imeAction = ImeAction.Done,
                            onImeAction = {
                                focusManager.clearFocus()
                                if (uiState.canConfirmReset) onSubmitConfirm()
                            }
                        )

                        PasswordChecklistCard(checklist = uiState.checklist)

                        val confirmError = uiState.confirmError?.asString()
                        if (confirmError != null) {
                            InlineErrorBanner(message = confirmError)
                        }

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSubmitConfirm()
                            },
                            enabled = uiState.canConfirmReset,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            if (uiState.isConfirmingReset) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onPrimary
                                )
                            } else {
                                Text(
                                    text = stringResource(Res.string.confirm_reset_submit),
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
private fun ConfirmPasswordResetScreenPreview() {
    JustDoneItTheme {
        ConfirmPasswordResetScreen(
            uiState = PasswordRecoveryUiState(
                companySlug = "justdoneit",
                identifier = "jan@firma.pl",
                resetCode = "AB2C-DEF3"
            ),
            onCompanySlugChanged = {},
            onIdentifierChanged = {},
            onResetCodeChanged = {},
            onNewPasswordChanged = {},
            onConfirmPasswordChanged = {},
            onToggleNewPasswordVisibility = {},
            onToggleConfirmPasswordVisibility = {},
            onSubmitConfirm = {},
            onBackClick = {}
        )
    }
}
