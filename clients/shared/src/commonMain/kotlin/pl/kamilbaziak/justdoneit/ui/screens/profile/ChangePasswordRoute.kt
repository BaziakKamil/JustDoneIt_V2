/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordViewModel

@Composable
fun ChangePasswordRoute(
    onPasswordChanged: () -> Unit,
    viewModel: ChangePasswordViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnPasswordChanged by rememberUpdatedState(onPasswordChanged)

    LaunchedEffect(state.succeeded) {
        if (state.succeeded) {
            viewModel.consumeSucceeded()
            currentOnPasswordChanged()
        }
    }

    ChangePasswordScreen(
        uiState = state,
        onCurrentPasswordChanged = viewModel::onCurrentPasswordChanged,
        onNewPasswordChanged = viewModel::onNewPasswordChanged,
        onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
        onToggleCurrentPasswordVisibility = viewModel::toggleCurrentPasswordVisibility,
        onToggleNewPasswordVisibility = viewModel::toggleNewPasswordVisibility,
        onToggleConfirmPasswordVisibility = viewModel::toggleConfirmPasswordVisibility,
        onSubmit = viewModel::submit
    )
}
