/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

class AndroidCompanySlugStorageTest {

    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("jdi_company_slug_test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun normalizesPersistsIgnoresBlankAndClearsCompanySlug() = runTest {
        val prefsFile = File(tempDir, "company_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { prefsFile }
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val first = AndroidCompanySlugStorage(
            dataStore = dataStore,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )
        assertEquals("", first.lastCompanySlug.value)

        first.saveCompanySlug("  BudMax ")
        assertEquals("budmax", first.lastCompanySlug.value)

        // Blank writes are ignored so accidental empty submissions never wipe saved code
        first.saveCompanySlug("   ")
        assertEquals("budmax", first.lastCompanySlug.value)

        val second = AndroidCompanySlugStorage(
            dataStore = dataStore,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )
        val reloaded = withTimeout(5_000L) {
            second.lastCompanySlug.first { it == "budmax" }
        }
        assertEquals("budmax", reloaded)

        second.clearCompanySlug()
        val clearedOnFirst = withTimeout(5_000L) {
            first.lastCompanySlug.first { it == "" }
        }
        assertEquals("", clearedOnFirst)
        assertEquals("", second.lastCompanySlug.value)
    }

    @Test
    fun ignoresIoExceptionOnWriteWithoutCrashingOrDivergingState() = runTest {
        val failingDataStore = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flowOf(androidx.datastore.preferences.core.emptyPreferences())
            override suspend fun updateData(
                transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences
            ): androidx.datastore.preferences.core.Preferences {
                throw java.io.IOException("Simulated disk full")
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = AndroidCompanySlugStorage(
            dataStore = failingDataStore,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )
        storage.saveCompanySlug("budmax")
        assertEquals("", storage.lastCompanySlug.value)
        storage.clearCompanySlug()
        assertEquals("", storage.lastCompanySlug.value)
    }
}
