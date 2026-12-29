/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.StatusColorSet
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
internal fun StatusPillSurface(
    colors: StatusColorSet,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tabular: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = colors.container,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.content,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = if (tabular) {
                    MaterialTheme.typography.labelMedium.tabular()
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun StatusPillSurfacePreview() {
    JustDoneItTheme {
        Surface {
            StatusPillSurface(
                colors = JustDoneItTheme.extendedColors.statusCompleted,
                icon = Icons.Rounded.CheckCircle,
                label = "Gotowy",
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
