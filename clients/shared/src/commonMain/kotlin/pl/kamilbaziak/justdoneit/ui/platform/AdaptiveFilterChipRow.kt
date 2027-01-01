/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

/**
 * Horizontally scrollable row of M3 filter chips using DESIGN.md tokens.
 */
@Composable
fun <T> AdaptiveFilterChipRow(
    options: List<FilterChipOption<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelected(option.value) },
                label = {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                shape = MaterialTheme.shapes.small,
                border = if (isSelected) {
                    BorderStroke(1.dp, colors.secondary)
                } else {
                    BorderStroke(1.dp, colors.outlineVariant)
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.surfaceVariant,
                    labelColor = colors.onSurfaceVariant,
                    selectedContainerColor = colors.secondaryContainer,
                    selectedLabelColor = colors.onSecondaryContainer,
                    selectedLeadingIconColor = colors.onSecondaryContainer
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .let { base -> if (option.testTag != null) base.testTag(option.testTag) else base }
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun AdaptiveFilterChipRowPreview() {
    JustDoneItTheme {
        Surface {
            AdaptiveFilterChipRow(
                options = listOf(
                    FilterChipOption("ACTIVE", "Aktywne"),
                    FilterChipOption("POOL", "Wolna pula"),
                    FilterChipOption("COMPLETED", "Do odbioru")
                ),
                selected = "ACTIVE",
                onSelected = {},
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}
