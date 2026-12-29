/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

/**
 * Marks the hosting dialog/window as secure while composed (e.g. `FLAG_SECURE` on Android)
 * so one-time temporary passwords cannot be captured by screenshots or recents thumbnails.
 */
@Composable
expect fun SecureDialogWindowEffect()

/**
 * Reports whether the current platform actually enforces OS-level screen-capture blocking
 * inside [SecureDialogWindowEffect].
 */
expect val isScreenCaptureProtectionSupported: Boolean
