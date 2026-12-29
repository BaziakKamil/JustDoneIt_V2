/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginViewModel

@Composable
fun LoginRoute(
    snackbarHostState: SnackbarHostState,
    onForgotPasswordClick: () -> Unit,
    viewModel: LoginViewModel = koinViewModel()
) {
    val loginState by viewModel.uiState.collectAsStateWithLifecycle()
    LoginScreen(
        uiState = loginState,
        snackbarHostState = snackbarHostState,
        onCompanySlugChanged = viewModel::onCompanySlugChanged,
        onUsernameChanged = viewModel::onUsernameChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
        onSubmit = viewModel::submit,
        onForgotPasswordClick = onForgotPasswordClick
    )
}
