/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val JustDoneItLightColorScheme = lightColorScheme(
    primary = Color(0xFF181B20),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7E7E2),
    onPrimaryContainer = Color(0xFF14161A),
    secondary = Color(0xFF2F5270),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7EFF5),
    onSecondaryContainer = Color(0xFF1A334A),
    background = Color(0xFFF5F5F2),
    onBackground = Color(0xFF14161A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161A),
    surfaceVariant = Color(0xFFEAEAE5),
    onSurfaceVariant = Color(0xFF4E535C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F8F5),
    surfaceContainer = Color(0xFFEAEAE5),
    surfaceContainerHigh = Color(0xFFE2E2DC),
    surfaceContainerHighest = Color(0xFFDADAD3),
    outline = Color(0xFFB5B5AE),
    outlineVariant = Color(0xFFD9D9D3),
    error = Color(0xFFA62626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9EAEA),
    onErrorContainer = Color(0xFF6E1818)
)

val JustDoneItDarkColorScheme = darkColorScheme(
    primary = Color(0xFFECECE6),
    onPrimary = Color(0xFF14161A),
    primaryContainer = Color(0xFF2A2E37),
    onPrimaryContainer = Color(0xFFEFEFE9),
    secondary = Color(0xFF8AB3D4),
    onSecondary = Color(0xFF0E2236),
    secondaryContainer = Color(0xFF1A2B3C),
    onSecondaryContainer = Color(0xFFCFE3F5),
    background = Color(0xFF111316),
    onBackground = Color(0xFFEFEFE9),
    surface = Color(0xFF1A1C21),
    onSurface = Color(0xFFEFEFE9),
    surfaceVariant = Color(0xFF23262D),
    onSurfaceVariant = Color(0xFFA2A7B0),
    surfaceContainerLowest = Color(0xFF0D0F12),
    surfaceContainerLow = Color(0xFF16181C),
    surfaceContainer = Color(0xFF23262D),
    surfaceContainerHigh = Color(0xFF2A2E37),
    surfaceContainerHighest = Color(0xFF343944),
    outline = Color(0xFF454B57),
    outlineVariant = Color(0xFF2D313A),
    error = Color(0xFFE57373),
    onError = Color(0xFF2B0B0B),
    errorContainer = Color(0xFF331919),
    onErrorContainer = Color(0xFFF5C2C2)
)

@Immutable
data class StatusColorSet(
    val content: Color,
    val container: Color,
    val border: Color
)

@Immutable
data class JustDoneItExtendedColors(
    val accentMuted: Color,
    val accentMutedContainer: Color,
    val statusPlanned: StatusColorSet,
    val statusInProgress: StatusColorSet,
    val statusDelayed: StatusColorSet,
    val statusCompleted: StatusColorSet,
    val statusClosed: StatusColorSet,
    val materialOpen: StatusColorSet,
    val materialPrepared: StatusColorSet,
    val materialResolved: StatusColorSet,
    val webSidebarBackground: Color,
    val snackbarInfoContainer: Color,
    val snackbarSuccessContainer: Color,
    val snackbarErrorContainer: Color,
    val snackbarContent: Color
)

val LightExtendedColors = JustDoneItExtendedColors(
    accentMuted = Color(0xFF9E5631),
    accentMutedContainer = Color(0xFFF4EAE4),
    statusPlanned = StatusColorSet(
        content = Color(0xFF2F5270),
        container = Color(0xFFE8F0F6),
        border = Color(0xFFC4D6E5)
    ),
    statusInProgress = StatusColorSet(
        content = Color(0xFF1F5C50),
        container = Color(0xFFE5F1EE),
        border = Color(0xFFB6D8D0)
    ),
    statusDelayed = StatusColorSet(
        content = Color(0xFFA62626),
        container = Color(0xFFF9EAEA),
        border = Color(0xFFE8BEBE)
    ),
    statusCompleted = StatusColorSet(
        content = Color(0xFF235E3A),
        container = Color(0xFFE7F2EB),
        border = Color(0xFFB8DAC4)
    ),
    statusClosed = StatusColorSet(
        content = Color(0xFF4B515B),
        container = Color(0xFFEAEAE6),
        border = Color(0xFFCDCDC6)
    ),
    materialOpen = StatusColorSet(
        content = Color(0xFF9E4B22),
        container = Color(0xFFF7ECE5),
        border = Color(0xFFE4C3B0)
    ),
    materialPrepared = StatusColorSet(
        content = Color(0xFF2B5282),
        container = Color(0xFFE8EFF8),
        border = Color(0xFFBFCFE6)
    ),
    materialResolved = StatusColorSet(
        content = Color(0xFF235E3A),
        container = Color(0xFFE7F2EB),
        border = Color(0xFFB8DAC4)
    ),
    webSidebarBackground = Color(0xFF16181C),
    snackbarInfoContainer = Color(0xFF1C1F26),
    snackbarSuccessContainer = Color(0xFF1E5233),
    snackbarErrorContainer = Color(0xFF991B1B),
    snackbarContent = Color(0xFFFFFFFF)
)

val DarkExtendedColors = JustDoneItExtendedColors(
    accentMuted = Color(0xFFCC855C),
    accentMutedContainer = Color(0xFF2E211A),
    statusPlanned = StatusColorSet(
        content = Color(0xFF8FB8DB),
        container = Color(0xFF172738),
        border = Color(0xFF28425E)
    ),
    statusInProgress = StatusColorSet(
        content = Color(0xFF6CC2B0),
        container = Color(0xFF132A25),
        border = Color(0xFF234B43)
    ),
    statusDelayed = StatusColorSet(
        content = Color(0xFFE88A8A),
        container = Color(0xFF331919),
        border = Color(0xFF5C2B2B)
    ),
    statusCompleted = StatusColorSet(
        content = Color(0xFF7CC998),
        container = Color(0xFF152B1E),
        border = Color(0xFF264D36)
    ),
    statusClosed = StatusColorSet(
        content = Color(0xFFA8AEB8),
        container = Color(0xFF24272E),
        border = Color(0xFF3A3F4B)
    ),
    materialOpen = StatusColorSet(
        content = Color(0xFFD9956C),
        container = Color(0xFF311F15),
        border = Color(0xFF593825)
    ),
    materialPrepared = StatusColorSet(
        content = Color(0xFF8FB4E0),
        container = Color(0xFF19263D),
        border = Color(0xFF2B4269)
    ),
    materialResolved = StatusColorSet(
        content = Color(0xFF7CC998),
        container = Color(0xFF152B1E),
        border = Color(0xFF264D36)
    ),
    webSidebarBackground = Color(0xFF0D0F12),
    snackbarInfoContainer = Color(0xFF1C1F26),
    snackbarSuccessContainer = Color(0xFF1E5233),
    snackbarErrorContainer = Color(0xFF991B1B),
    snackbarContent = Color(0xFFFFFFFF)
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
