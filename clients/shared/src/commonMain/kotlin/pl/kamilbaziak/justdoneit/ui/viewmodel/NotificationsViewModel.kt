/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.snackbar_notifications_all_read
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.domain.NotificationsStateHolder
import pl.kamilbaziak.justdoneit.domain.NotificationsUiState
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

class NotificationsViewModel(
    private val stateHolder: NotificationsStateHolder
) : ViewModel() {
    val uiState: StateFlow<NotificationsUiState> = stateHolder.state

    private val _snackbarEvents = MutableSharedFlow<UiSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<UiSnackbarEvent> = _snackbarEvents.asSharedFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            stateHolder.refresh()
        }
    }

    fun setUnreadOnly(enabled: Boolean) {
        viewModelScope.launch {
            stateHolder.setUnreadOnly(enabled)
        }
    }

    fun loadNextPage() {
        viewModelScope.launch {
            val result = stateHolder.loadNextPage()
            if (result is ApiResult.Failure) {
                _snackbarEvents.tryEmit(
                    UiSnackbarEvent(result.error.toUiText(), SnackbarTone.ERROR)
                )
            }
        }
    }

    fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            val result = stateHolder.markAsRead(notificationId)
            if (result is ApiResult.Failure) {
                _snackbarEvents.tryEmit(
                    UiSnackbarEvent(result.error.toUiText(), SnackbarTone.ERROR)
                )
            }
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            when (val result = stateHolder.markAllAsRead()) {
                is ApiResult.Success -> {
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(
                            message = UiText.StringResourceText(Res.string.snackbar_notifications_all_read),
                            tone = SnackbarTone.SUCCESS
                        )
                    )
                }
                is ApiResult.Failure -> {
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(result.error.toUiText(), SnackbarTone.ERROR)
                    )
                }
            }
        }
    }
}
