/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Runtime toggle controlling whether Compose `testTag` values are exposed as Android
 * accessibility resource IDs. Disabled by default so release builds expose zero extra UI IDs.
 */
object AndroidTestTagsConfig {
    @Volatile
    var enabled: Boolean = false
}

actual fun Modifier.enableTestTagsAsResourceId(): Modifier =
    if (AndroidTestTagsConfig.enabled) {
        semantics { testTagsAsResourceId = true }
    } else {
        this
    }
