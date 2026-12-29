/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_active
import justdoneit.shared.generated.resources.common_inactive
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun ActiveStatusPill(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = JustDoneItTheme.extendedColors
    if (isActive) {
        StatusPillSurface(
            colors = extended.statusCompleted,
            icon = Icons.Rounded.CheckCircle,
            label = stringResource(Res.string.common_active),
            modifier = modifier
        )
    } else {
        StatusPillSurface(
            colors = extended.statusClosed,
            icon = Icons.Rounded.Block,
            label = stringResource(Res.string.common_inactive),
            modifier = modifier
        )
    }
}

@PreviewLightDark
@Composable
private fun ActiveStatusPillPreview() {
    JustDoneItTheme {
        Surface {
            ActiveStatusPill(isActive = true, modifier = Modifier.padding(12.dp))
        }
    }
}
