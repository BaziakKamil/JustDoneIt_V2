package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf

enum class PlatformStyle {
    AndroidM3,
    IosNative,
    WebOffice
}

val LocalPlatformStyle = staticCompositionLocalOf { PlatformStyle.AndroidM3 }

expect val currentPlatformStyle: PlatformStyle
