/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberSensitiveClipboardCopier(): (label: String, secret: String) -> Boolean = remember {
    // Web clipboard integration will be completed in Sprint 7 (WEB-02).
    { _, _ -> false }
}
