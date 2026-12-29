/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode
import pl.kamilbaziak.justdoneit.ui.theme.ThemePreferenceStorage

class ProfileViewModel(
    private val sessionManager: SessionManager,
    private val themePreferenceStorage: ThemePreferenceStorage
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themePreferenceStorage.themeMode

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _errorMessage = MutableStateFlow<UiText?>(null)
    val errorMessage: StateFlow<UiText?> = _errorMessage.asStateFlow()

    fun refreshProfile() {
        if (!_isRefreshing.compareAndSet(expect = false, update = true)) return
        _errorMessage.value = null
        viewModelScope.launch {
            try {
                when (val result = sessionManager.restoreSession()) {
                    is ApiResult.Success -> _errorMessage.value = null
                    is ApiResult.Failure -> {
                        _errorMessage.value = result.error.toUiText()
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferenceStorage.setThemeMode(mode)
        }
    }

    fun logout() {
        viewModelScope.launch {
            sessionManager.logout()
        }
    }
}
