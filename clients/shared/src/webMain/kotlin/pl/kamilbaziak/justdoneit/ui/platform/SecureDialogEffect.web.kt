/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

actual val isScreenCaptureProtectionSupported: Boolean = false

@Composable
actual fun SecureDialogWindowEffect() {
    // Browsers do not expose a window FLAG_SECURE API.
}
