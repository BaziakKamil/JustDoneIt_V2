/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.common.resolveString
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.viewmodel.TeamViewModel

/**
 * Feature route for team management. Callers MUST invoke this composable only for managers
 * (`ADMIN` or `SUPERVISOR`) so [TeamViewModel] is never allocated for `WORKER` sessions.
 */
@Composable
fun TeamRoute(
    shellViewModelStoreOwner: ViewModelStoreOwner,
    isAdmin: Boolean,
    snackbarHostState: SnackbarHostState,
    createUserTrigger: SharedFlow<Unit>,
    viewModel: TeamViewModel = koinViewModel(viewModelStoreOwner = shellViewModelStoreOwner)
) {
    val teamState by viewModel.uiState.collectAsStateWithLifecycle()
    val createFormState by viewModel.createFormState.collectAsStateWithLifecycle()
    val editFormState by viewModel.editFormState.collectAsStateWithLifecycle()
    val pendingResetUser by viewModel.pendingResetUser.collectAsStateWithLifecycle()
    val tempPasswordDialog by viewModel.tempPasswordDialog.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel, createUserTrigger, isAdmin) {
        launch {
            viewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message.resolveString(), event.tone)
            }
        }
        if (isAdmin) {
            launch {
                createUserTrigger.collect {
                    viewModel.openCreateUserSheet()
                }
            }
        }
    }

    TeamScreen(
        uiState = teamState,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSearchSubmit = viewModel::submitSearch,
        onRoleFilterSelected = viewModel::setRoleFilter,
        onActiveFilterSelected = viewModel::setActiveFilter,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onEditUserClick = viewModel::openEditUserSheet,
        onResetPasswordClick = viewModel::requestPasswordReset,
        onToggleActiveClick = viewModel::toggleUserActive
    )

    if (isAdmin) {
        CreateUserSheet(
            state = createFormState,
            onDismiss = viewModel::dismissCreateUserSheet,
            onUsernameChanged = viewModel::onCreateUsernameChanged,
            onFullNameChanged = viewModel::onCreateFullNameChanged,
            onSpecializationChanged = viewModel::onCreateSpecializationChanged,
            onRoleSelected = viewModel::onCreateRoleSelected,
            onEmailChanged = viewModel::onCreateEmailChanged,
            onPhoneChanged = viewModel::onCreatePhoneChanged,
            onSubmit = viewModel::submitCreateUser
        )

        EditUserSheet(
            state = editFormState,
            onDismiss = viewModel::dismissEditUserSheet,
            onFullNameChanged = viewModel::onEditFullNameChanged,
            onSpecializationChanged = viewModel::onEditSpecializationChanged,
            onRoleSelected = viewModel::onEditRoleSelected,
            onEmailChanged = viewModel::onEditEmailChanged,
            onPhoneChanged = viewModel::onEditPhoneChanged,
            onActiveChanged = viewModel::onEditActiveChanged,
            onSubmit = viewModel::submitEditUser
        )

        pendingResetUser?.let { target ->
            ResetPasswordConfirmDialog(
                targetUser = target,
                onConfirm = viewModel::confirmPasswordReset,
                onDismiss = viewModel::dismissPasswordResetConfirmation
            )
        }

        TempPasswordDialog(
            data = tempPasswordDialog,
            onDismiss = viewModel::dismissTempPasswordDialog
        )
    }
}
