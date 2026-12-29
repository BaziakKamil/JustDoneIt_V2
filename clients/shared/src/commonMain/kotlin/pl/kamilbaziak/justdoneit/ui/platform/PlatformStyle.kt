/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf

enum class PlatformStyle {
    AndroidM3,
    IosNative,
    WebOffice
}

val LocalPlatformStyle = staticCompositionLocalOf { PlatformStyle.AndroidM3 }

expect val currentPlatformStyle: PlatformStyle
