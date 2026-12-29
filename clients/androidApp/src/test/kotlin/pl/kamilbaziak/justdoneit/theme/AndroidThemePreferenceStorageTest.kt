/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.theme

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
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode

class AndroidThemePreferenceStorageTest {

    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("jdi_theme_prefs_test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun defaultsToSystemAndPersistsAcrossInstances() = runTest {
        val prefsFile = File(tempDir, "ui_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { prefsFile }
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val first = AndroidThemePreferenceStorage(
            dataStore = dataStore,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )
        assertEquals(ThemeMode.SYSTEM, first.themeMode.value)

        first.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, first.themeMode.value)

        // Fresh observer on the same DataStore reloads persisted DARK
        val second = AndroidThemePreferenceStorage(
            dataStore = dataStore,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )
        val reloaded = withTimeout(5_000L) {
            second.themeMode.first { it == ThemeMode.DARK }
        }
        assertEquals(ThemeMode.DARK, reloaded)

        second.setThemeMode(ThemeMode.LIGHT)
        val updatedOnFirst = withTimeout(5_000L) {
            first.themeMode.first { it == ThemeMode.LIGHT }
        }
        assertEquals(ThemeMode.LIGHT, updatedOnFirst)
        assertEquals(ThemeMode.LIGHT, second.themeMode.value)
    }
}
