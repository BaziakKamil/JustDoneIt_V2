/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryViewModel

@Composable
fun ConfirmPasswordResetRoute(
    recoveryStoreOwner: ViewModelStoreOwner,
    onResetCompleted: () -> Unit,
    onBackClick: () -> Unit,
    viewModel: PasswordRecoveryViewModel = koinViewModel(viewModelStoreOwner = recoveryStoreOwner)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnResetCompleted by rememberUpdatedState(onResetCompleted)

    LaunchedEffect(state.resetCompleted) {
        if (state.resetCompleted) {
            viewModel.consumeResetCompleted()
            currentOnResetCompleted()
        }
    }

    ConfirmPasswordResetScreen(
        uiState = state,
        onCompanySlugChanged = viewModel::onCompanySlugChanged,
        onIdentifierChanged = viewModel::onIdentifierChanged,
        onResetCodeChanged = viewModel::onResetCodeChanged,
        onNewPasswordChanged = viewModel::onNewPasswordChanged,
        onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
        onToggleNewPasswordVisibility = viewModel::toggleNewPasswordVisibility,
        onToggleConfirmPasswordVisibility = viewModel::toggleConfirmPasswordVisibility,
        onSubmitConfirm = viewModel::submitConfirmReset,
        onBackClick = onBackClick
    )
}
