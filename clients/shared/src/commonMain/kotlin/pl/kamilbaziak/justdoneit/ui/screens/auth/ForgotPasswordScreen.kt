/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.forgot_password_admin_hint
import justdoneit.shared.generated.resources.forgot_password_back_description
import justdoneit.shared.generated.resources.forgot_password_have_code
import justdoneit.shared.generated.resources.forgot_password_identifier_label
import justdoneit.shared.generated.resources.forgot_password_identifier_placeholder
import justdoneit.shared.generated.resources.forgot_password_sent_icon_description
import justdoneit.shared.generated.resources.forgot_password_step_description
import justdoneit.shared.generated.resources.forgot_password_step_title
import justdoneit.shared.generated.resources.forgot_password_submit
import justdoneit.shared.generated.resources.forgot_password_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.CompanySlugTextField
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(
    uiState: PasswordRecoveryUiState,
    onCompanySlugChanged: (String) -> Unit,
    onIdentifierChanged: (String) -> Unit,
    onSubmitRequest: () -> Unit,
    onProceedToConfirm: () -> Unit,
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
                        text = stringResource(Res.string.forgot_password_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.forgot_password_back_description)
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
                            text = stringResource(Res.string.forgot_password_step_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(Res.string.forgot_password_step_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )

                        CompanySlugTextField(
                            value = uiState.companySlug,
                            onValueChange = onCompanySlugChanged,
                            enabled = !uiState.isRequestingCode,
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        )

                        OutlinedTextField(
                            value = uiState.identifier,
                            onValueChange = onIdentifierChanged,
                            label = { Text(stringResource(Res.string.forgot_password_identifier_label)) },
                            placeholder = {
                                Text(stringResource(Res.string.forgot_password_identifier_placeholder))
                            },
                            singleLine = true,
                            enabled = !uiState.isRequestingCode,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    if (uiState.canRequestCode) onSubmitRequest()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val requestError = uiState.requestError?.asString()
                        if (requestError != null) {
                            InlineErrorBanner(message = requestError)
                        }

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSubmitRequest()
                            },
                            enabled = uiState.canRequestCode,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            if (uiState.isRequestingCode) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onPrimary
                                )
                            } else {
                                Text(
                                    text = stringResource(Res.string.forgot_password_submit),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        val confirmationMessage = uiState.requestConfirmationMessage?.asString()
                        if (uiState.requestSubmitted && confirmationMessage != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                color = JustDoneItTheme.extendedColors.statusCompleted.container,
                                border = BorderStroke(
                                    1.dp,
                                    JustDoneItTheme.extendedColors.statusCompleted.border
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MarkEmailRead,
                                        contentDescription = stringResource(
                                            Res.string.forgot_password_sent_icon_description
                                        ),
                                        tint = JustDoneItTheme.extendedColors.statusCompleted.content,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = confirmationMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = JustDoneItTheme.extendedColors.statusCompleted.content
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onProceedToConfirm,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = stringResource(Res.string.forgot_password_have_code),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                InlineInfoBanner(
                    message = stringResource(Res.string.forgot_password_admin_hint)
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ForgotPasswordScreenPreview() {
    JustDoneItTheme {
        ForgotPasswordScreen(
            uiState = PasswordRecoveryUiState(companySlug = "justdoneit", identifier = "jan@firma.pl"),
            onCompanySlugChanged = {},
            onIdentifierChanged = {},
            onSubmitRequest = {},
            onProceedToConfirm = {},
            onBackClick = {}
        )
    }
}
