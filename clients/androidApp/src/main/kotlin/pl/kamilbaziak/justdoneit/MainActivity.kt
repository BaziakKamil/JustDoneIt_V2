/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.android.ext.android.inject
import pl.kamilbaziak.justdoneit.ui.platform.enableTestTagsAsResourceId
import pl.kamilbaziak.justdoneit.ui.theme.ThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {
    private val themePreferenceStorage: ThemePreferenceStorage by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val themeMode by themePreferenceStorage.themeMode.collectAsStateWithLifecycle()
            val darkTheme = resolveDarkTheme(themeMode)

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (darkTheme) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                )
            }

            Box(modifier = Modifier.enableTestTagsAsResourceId()) {
                App()
            }
        }
    }
}
