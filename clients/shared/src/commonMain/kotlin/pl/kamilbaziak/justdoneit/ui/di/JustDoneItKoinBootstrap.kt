/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.di

import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatformTools
import pl.kamilbaziak.justdoneit.di.sharedKmpModules
import pl.kamilbaziak.justdoneit.network.ApiClientConfig

/**
 * Idempotently boots Koin with shared KMP and UI modules for non-Android entry points
 * (iOS `MainViewController` and Web `main`).
 */
fun ensureJustDoneItKoinStarted(
    apiBaseUrl: String,
    allowCleartextHttp: Boolean = false
) {
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return
    startKoin {
        modules(
            sharedKmpModules(
                config = ApiClientConfig(
                    baseUrl = apiBaseUrl,
                    allowCleartextHttp = allowCleartextHttp
                )
            ) + sharedUiModule + projectDetailUiModule()
        )
    }
}
