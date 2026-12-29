/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import pl.kamilbaziak.justdoneit.ui.navigation.JustDoneItRoot
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.ThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.theme.resolveDarkTheme

@Composable
fun App() {
    val themePreferenceStorage: ThemePreferenceStorage = koinInject()
    val themeMode by themePreferenceStorage.themeMode.collectAsStateWithLifecycle()
    JustDoneItTheme(darkTheme = resolveDarkTheme(themeMode)) {
        JustDoneItRoot()
    }
}
