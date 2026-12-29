/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

interface ThemePreferenceStorage {
    val themeMode: StateFlow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
}

class InMemoryThemePreferenceStorage(
    initialMode: ThemeMode = ThemeMode.SYSTEM
) : ThemePreferenceStorage {
    private val _themeMode = MutableStateFlow(initialMode)
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
    }
}
