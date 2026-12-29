/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

/**
 * Top bar `+` creation action shared across Android M3 and iOS (never a floating FAB).
 */
@Composable
fun AdaptiveTopBarCreateAction(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onBackground
        )
    }
}

@PreviewLightDark
@Composable
private fun AdaptiveTopBarCreateActionPreview() {
    JustDoneItTheme {
        Surface {
            AdaptiveTopBarCreateAction(
                contentDescription = "Nowy projekt",
                onClick = {},
                modifier = Modifier.padding(8.dp)
            )
        }
    }
}
