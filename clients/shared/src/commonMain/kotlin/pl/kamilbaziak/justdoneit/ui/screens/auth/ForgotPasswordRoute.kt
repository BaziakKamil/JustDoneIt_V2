/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryViewModel

@Composable
fun ForgotPasswordRoute(
    recoveryStoreOwner: ViewModelStoreOwner,
    onProceedToConfirm: () -> Unit,
    onBackClick: () -> Unit,
    viewModel: PasswordRecoveryViewModel = koinViewModel(viewModelStoreOwner = recoveryStoreOwner)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ForgotPasswordScreen(
        uiState = state,
        onCompanySlugChanged = viewModel::onCompanySlugChanged,
        onIdentifierChanged = viewModel::onIdentifierChanged,
        onSubmitRequest = viewModel::submitForgotPassword,
        onProceedToConfirm = onProceedToConfirm,
        onBackClick = onBackClick
    )
}
