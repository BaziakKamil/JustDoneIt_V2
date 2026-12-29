/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.auth.SessionState
import pl.kamilbaziak.justdoneit.auth.UnauthenticatedReason
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.ErrorContext
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.toUiText

class SessionViewModel(
    private val sessionManager: SessionManager,
    autoRestore: Boolean = true
) : ViewModel() {

    val sessionState: StateFlow<SessionState> = sessionManager.sessionState

    private val _restoreError = MutableStateFlow<UiText?>(null)
    val restoreError: StateFlow<UiText?> = _restoreError.asStateFlow()

    private val _isRestoring = MutableStateFlow(false)
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    private var expiryNoticeConsumed = false
    private var activeScopeKey: Any? = null
    private var activeScopedStore: ViewModelStore? = null

    init {
        viewModelScope.launch {
            sessionManager.sessionState.collect { state ->
                val isSessionExpired = state is SessionState.Unauthenticated &&
                    state.reason == UnauthenticatedReason.SESSION_EXPIRED
                if (!isSessionExpired) {
                    expiryNoticeConsumed = false
                }
            }
        }
        if (autoRestore) {
            retryRestore()
        }
    }

    /**
     * Hosts a single active child [ViewModelStore] inside this Activity-scoped [ViewModel]
     * so child ViewModels (and `429` countdowns / draft inputs) survive screen rotation,
     * while being cleared immediately whenever [scopeKey] changes (logout, account switch,
     * or transition between Auth / MustChangePassword / Authenticated branches).
     */
    fun viewModelStoreFor(scopeKey: Any): ViewModelStore {
        val current = activeScopedStore
        if (activeScopeKey == scopeKey && current != null) {
            return current
        }
        current?.clear()
        return ViewModelStore().also { newStore ->
            activeScopeKey = scopeKey
            activeScopedStore = newStore
        }
    }

    fun consumeSessionExpiredNotice(): Boolean {
        if (expiryNoticeConsumed) return false
        expiryNoticeConsumed = true
        return true
    }

    fun retryRestore() {
        if (!_isRestoring.compareAndSet(expect = false, update = true)) return
        _restoreError.value = null
        viewModelScope.launch {
            try {
                when (val result = sessionManager.restoreSession()) {
                    is ApiResult.Success -> _restoreError.value = null
                    is ApiResult.Failure -> {
                        if (sessionManager.sessionState.value is SessionState.Loading) {
                            _restoreError.value = result.error.toUiText(ErrorContext.SESSION_RESTORE)
                        }
                    }
                }
            } finally {
                _isRestoring.value = false
            }
        }
    }

    fun logout() {
        expiryNoticeConsumed = false
        viewModelScope.launch {
            sessionManager.logout()
        }
    }

    override fun onCleared() {
        activeScopedStore?.clear()
        activeScopedStore = null
        activeScopeKey = null
        super.onCleared()
    }
}
