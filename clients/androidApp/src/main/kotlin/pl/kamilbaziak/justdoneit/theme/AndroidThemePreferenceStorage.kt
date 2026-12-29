/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode
import pl.kamilbaziak.justdoneit.ui.theme.ThemePreferenceStorage

private val Context.uiPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AndroidThemePreferenceStorage.DATASTORE_NAME
)

class AndroidThemePreferenceStorage(
    private val dataStore: DataStore<Preferences>,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher)
) : ThemePreferenceStorage {

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    init {
        scope.launch {
            dataStore.data
                .catch { throwable ->
                    if (throwable is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw throwable
                    }
                }
                .map { preferences ->
                    val raw = preferences[THEME_MODE_KEY]
                    ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
                }
                .collect { mode ->
                    _themeMode.value = mode
                }
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode.name
        }
    }

    companion object {
        const val DATASTORE_NAME = "justdoneit_ui_preferences"
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")

        fun create(context: Context): AndroidThemePreferenceStorage =
            AndroidThemePreferenceStorage(context.applicationContext.uiPreferencesDataStore)
    }
}
