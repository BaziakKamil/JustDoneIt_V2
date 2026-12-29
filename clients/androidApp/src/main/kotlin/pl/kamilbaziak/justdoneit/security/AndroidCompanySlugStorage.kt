/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Context.companyPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AndroidCompanySlugStorage.DATASTORE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class AndroidCompanySlugStorage(
    private val dataStore: DataStore<Preferences>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher)
) : CompanySlugStorage {

    private val _lastCompanySlug = MutableStateFlow("")
    override val lastCompanySlug: StateFlow<String> = _lastCompanySlug.asStateFlow()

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
                    normalizeCompanySlug(preferences[LAST_COMPANY_SLUG_KEY]).orEmpty()
                }
                .collect { slug ->
                    _lastCompanySlug.value = slug
                }
        }
    }

    override suspend fun saveCompanySlug(slug: String) {
        val normalized = normalizeCompanySlug(slug) ?: return
        // Complete non-cancellably so AuthNavHost teardown after login cannot drop the write,
        // and update the StateFlow only after DataStore succeeds so UI stays consistent with disk.
        withContext(ioDispatcher + NonCancellable) {
            try {
                dataStore.edit { preferences ->
                    preferences[LAST_COMPANY_SLUG_KEY] = normalized
                }
                _lastCompanySlug.value = normalized
            } catch (_: IOException) {
                // Best-effort non-secret preference; never crash post-login flow on storage errors.
            }
        }
    }

    override suspend fun clearCompanySlug() {
        withContext(ioDispatcher + NonCancellable) {
            try {
                dataStore.edit { preferences ->
                    preferences.remove(LAST_COMPANY_SLUG_KEY)
                }
                _lastCompanySlug.value = ""
            } catch (_: IOException) {
                // Best-effort non-secret preference; keep StateFlow aligned with disk on error.
            }
        }
    }

    companion object {
        const val DATASTORE_NAME = "justdoneit_company_preferences"
        private val LAST_COMPANY_SLUG_KEY = stringPreferencesKey("last_company_slug")

        fun create(context: Context): AndroidCompanySlugStorage =
            AndroidCompanySlugStorage(context.applicationContext.companyPreferencesDataStore)
    }
}
