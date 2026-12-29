/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.notifications

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.common.resolveString
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.viewmodel.NotificationsViewModel

@Composable
fun NotificationsRoute(
    shellViewModelStoreOwner: ViewModelStoreOwner,
    snackbarHostState: SnackbarHostState,
    onOpenProject: (String) -> Unit,
    viewModel: NotificationsViewModel = koinViewModel(viewModelStoreOwner = shellViewModelStoreOwner)
) {
    val notificationsState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.showJustDoneItSnackbar(event.message.resolveString(), event.tone)
        }
    }

    NotificationsScreen(
        uiState = notificationsState,
        onUnreadOnlyChanged = viewModel::setUnreadOnly,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onMarkAllAsRead = viewModel::markAllAsRead,
        onNotificationClick = { notification ->
            if (!notification.isRead) {
                viewModel.markAsRead(notification.id)
            }
            notification.projectId?.let(onOpenProject)
        }
    )
}
