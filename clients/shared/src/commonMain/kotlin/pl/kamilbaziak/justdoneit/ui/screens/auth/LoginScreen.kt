/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.brand_logo_description
import justdoneit.shared.generated.resources.brand_name
import justdoneit.shared.generated.resources.brand_tagline
import justdoneit.shared.generated.resources.ic_justdoneit_logo_dark
import justdoneit.shared.generated.resources.login_forgot_password
import justdoneit.shared.generated.resources.login_password_label
import justdoneit.shared.generated.resources.login_rate_limit_icon_description
import justdoneit.shared.generated.resources.login_rate_limit_message
import justdoneit.shared.generated.resources.login_submit
import justdoneit.shared.generated.resources.login_username_label
import justdoneit.shared.generated.resources.login_username_placeholder
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.CompanySlugTextField
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.PasswordTextField
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveBottomSnackbarHost
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginUiState

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    snackbarHostState: SnackbarHostState,
    onCompanySlugChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        snackbarHost = { AdaptiveBottomSnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_justdoneit_logo_dark),
                    contentDescription = stringResource(Res.string.brand_logo_description),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.large)
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.brand_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground
                    )
                    Text(
                        text = stringResource(Res.string.brand_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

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
                        CompanySlugTextField(
                            value = uiState.companySlug,
                            onValueChange = onCompanySlugChanged,
                            enabled = !uiState.isSubmitting,
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            modifier = Modifier.testTag(UiTestTags.LOGIN_COMPANY_SLUG_FIELD)
                        )

                        OutlinedTextField(
                            value = uiState.username,
                            onValueChange = onUsernameChanged,
                            label = { Text(stringResource(Res.string.login_username_label)) },
                            placeholder = { Text(stringResource(Res.string.login_username_placeholder)) },
                            singleLine = true,
                            enabled = !uiState.isSubmitting,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(UiTestTags.LOGIN_USERNAME_FIELD)
                        )

                        PasswordTextField(
                            value = uiState.password,
                            onValueChange = onPasswordChanged,
                            label = stringResource(Res.string.login_password_label),
                            visible = uiState.isPasswordVisible,
                            onToggleVisibility = onTogglePasswordVisibility,
                            enabled = !uiState.isSubmitting,
                            imeAction = ImeAction.Done,
                            visibilityToggleTestTag = UiTestTags.LOGIN_PASSWORD_VISIBILITY_TOGGLE,
                            modifier = Modifier.testTag(UiTestTags.LOGIN_PASSWORD_FIELD),
                            onImeAction = {
                                focusManager.clearFocus()
                                if (uiState.canSubmit) onSubmit()
                            }
                        )

                        val errorMessage = uiState.errorMessage?.asString()
                        if (uiState.rateLimitRemainingSeconds > 0L) {
                            RateLimitBanner(remainingSeconds = uiState.rateLimitRemainingSeconds)
                        } else if (errorMessage != null) {
                            InlineErrorBanner(
                                message = errorMessage,
                                modifier = Modifier.testTag(UiTestTags.LOGIN_ERROR_BANNER)
                            )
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
                                .heightIn(min = 48.dp)
                                .testTag(UiTestTags.LOGIN_SUBMIT_BUTTON)
                        ) {
                            if (uiState.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onPrimary
                                )
                            } else {
                                Text(
                                    text = stringResource(Res.string.login_submit),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(
                                onClick = onForgotPasswordClick,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.login_forgot_password),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RateLimitBanner(remainingSeconds: Long) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = colors.errorContainer,
        border = BorderStroke(1.dp, JustDoneItTheme.extendedColors.statusDelayed.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LockClock,
                contentDescription = stringResource(Res.string.login_rate_limit_icon_description),
                tint = colors.onErrorContainer,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(Res.string.login_rate_limit_message, remainingSeconds),
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = colors.onErrorContainer
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun LoginScreenPreview() {
    JustDoneItTheme {
        LoginScreen(
            uiState = LoginUiState(companySlug = "justdoneit", username = "k.baziak"),
            snackbarHostState = remember { SnackbarHostState() },
            onCompanySlugChanged = {},
            onUsernameChanged = {},
            onPasswordChanged = {},
            onTogglePasswordVisibility = {},
            onSubmit = {},
            onForgotPasswordClick = {}
        )
    }
}
