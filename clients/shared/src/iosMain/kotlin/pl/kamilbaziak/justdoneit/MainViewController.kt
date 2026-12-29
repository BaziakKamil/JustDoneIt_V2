/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit

import androidx.compose.ui.window.ComposeUIViewController
import pl.kamilbaziak.justdoneit.ui.di.ensureJustDoneItKoinStarted

private const val DEFAULT_IOS_API_BASE_URL = "https://api.justdoneit.pl/api/v1"

fun MainViewController() = ComposeUIViewController {
    App()
}.also {
    ensureJustDoneItKoinStarted(apiBaseUrl = DEFAULT_IOS_API_BASE_URL)
}
