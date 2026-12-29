/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import pl.kamilbaziak.justdoneit.ui.di.ensureJustDoneItKoinStarted

private const val DEFAULT_WEB_API_BASE_URL = "https://api.justdoneit.pl/api/v1"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ensureJustDoneItKoinStarted(apiBaseUrl = DEFAULT_WEB_API_BASE_URL)
    ComposeViewport {
        App()
    }
}
