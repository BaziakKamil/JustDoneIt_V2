/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.force_change_password_current_label
import justdoneit.shared.generated.resources.force_change_password_description
import justdoneit.shared.generated.resources.force_change_password_logout_description
import justdoneit.shared.generated.resources.force_change_password_submit
import justdoneit.shared.generated.resources.force_change_password_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.components.ChangePasswordFormCard
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForceChangePasswordScreen(
    user: UserProfile,
    uiState: ChangePasswordUiState,
    onCurrentPasswordChanged: (String) -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onToggleCurrentPasswordVisibility: () -> Unit,
    onToggleNewPasswordVisibility: () -> Unit,
    onToggleConfirmPasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.force_change_password_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    IconButton(onClick = onLogoutClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(
                                Res.string.force_change_password_logout_description
                            )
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
                InlineInfoBanner(
                    message = stringResource(Res.string.force_change_password_description, user.fullName)
                )

                ChangePasswordFormCard(
                    uiState = uiState,
                    currentPasswordLabel = stringResource(Res.string.force_change_password_current_label),
                    submitLabel = stringResource(Res.string.force_change_password_submit),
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
}

private val previewForceChangeUser = UserProfile(
    id = "user-1",
    username = "t.nowak",
    fullName = "Tomasz Nowak",
    email = null,
    phone = null,
    specialization = "glazurnik",
    role = UserRole.WORKER,
    isActive = true,
    mustChangePassword = true
)

@PreviewLightDark
@Composable
private fun ForceChangePasswordScreenPreview() {
    JustDoneItTheme {
        ForceChangePasswordScreen(
            user = previewForceChangeUser,
            uiState = ChangePasswordUiState(),
            onCurrentPasswordChanged = {},
            onNewPasswordChanged = {},
            onConfirmPasswordChanged = {},
            onToggleCurrentPasswordVisibility = {},
            onToggleNewPasswordVisibility = {},
            onToggleConfirmPasswordVisibility = {},
            onSubmit = {},
            onLogoutClick = {}
        )
    }
}
