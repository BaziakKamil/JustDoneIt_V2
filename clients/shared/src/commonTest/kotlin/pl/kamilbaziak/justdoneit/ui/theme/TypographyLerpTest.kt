/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.lerp
import androidx.compose.ui.unit.TextUnitType
import kotlin.test.Test
import kotlin.test.assertNotEquals

class TypographyLerpTest {

    private val allTypographyStyles: List<Pair<String, TextStyle>> = listOf(
        "displayLarge" to JustDoneItTypography.displayLarge,
        "displayMedium" to JustDoneItTypography.displayMedium,
        "displaySmall" to JustDoneItTypography.displaySmall,
        "headlineLarge" to JustDoneItTypography.headlineLarge,
        "headlineMedium" to JustDoneItTypography.headlineMedium,
        "headlineSmall" to JustDoneItTypography.headlineSmall,
        "titleLarge" to JustDoneItTypography.titleLarge,
        "titleMedium" to JustDoneItTypography.titleMedium,
        "titleSmall" to JustDoneItTypography.titleSmall,
        "bodyLarge" to JustDoneItTypography.bodyLarge,
        "bodyMedium" to JustDoneItTypography.bodyMedium,
        "bodySmall" to JustDoneItTypography.bodySmall,
        "labelLarge" to JustDoneItTypography.labelLarge,
        "labelMedium" to JustDoneItTypography.labelMedium,
        "labelSmall" to JustDoneItTypography.labelSmall
    )

    @Test
    fun lerpSucceedsAcrossAllTypographyStylePairs() {
        for ((startName, startStyle) in allTypographyStyles) {
            for ((stopName, stopStyle) in allTypographyStyles) {
                try {
                    lerp(start = startStyle, stop = stopStyle, fraction = 0.5f)
                } catch (exception: IllegalArgumentException) {
                    throw AssertionError(
                        "TextStyle.lerp failed for $startName -> $stopName: ${exception.message}",
                        exception
                    )
                }
            }
        }
    }

    @Test
    fun noTypographyStyleUsesEmUnits() {
        for ((styleName, style) in allTypographyStyles) {
            assertNotEquals(
                TextUnitType.Em,
                style.fontSize.type,
                "$styleName.fontSize must not use Em units"
            )
            assertNotEquals(
                TextUnitType.Em,
                style.lineHeight.type,
                "$styleName.lineHeight must not use Em units"
            )
            assertNotEquals(
                TextUnitType.Em,
                style.letterSpacing.type,
                "$styleName.letterSpacing must not use Em units"
            )
        }
    }
}
