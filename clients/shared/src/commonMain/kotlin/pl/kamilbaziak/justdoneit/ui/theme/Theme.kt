/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import pl.kamilbaziak.justdoneit.ui.platform.LocalPlatformStyle
import pl.kamilbaziak.justdoneit.ui.platform.PlatformStyle
import pl.kamilbaziak.justdoneit.ui.platform.currentPlatformStyle

object JustDoneItTheme {
    val extendedColors: JustDoneItExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current

    val platformStyle: PlatformStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalPlatformStyle.current
}

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun JustDoneItTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    platformStyle: PlatformStyle = currentPlatformStyle,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JustDoneItDarkColorScheme else JustDoneItLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
        LocalPlatformStyle provides platformStyle
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JustDoneItTypography,
            shapes = JustDoneItShapes,
            content = content
        )
    }
}
