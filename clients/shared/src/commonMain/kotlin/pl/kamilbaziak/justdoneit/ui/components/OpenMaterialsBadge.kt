/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.material_shortage_count
import org.jetbrains.compose.resources.pluralStringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun OpenMaterialsBadge(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    StatusPillSurface(
        colors = JustDoneItTheme.extendedColors.materialOpen,
        icon = Icons.Rounded.Inventory2,
        label = pluralStringResource(Res.plurals.material_shortage_count, count, count),
        tabular = true,
        modifier = modifier
    )
}

@PreviewLightDark
@Composable
private fun OpenMaterialsBadgePreview() {
    JustDoneItTheme {
        Surface {
            OpenMaterialsBadge(count = 3, modifier = Modifier.padding(12.dp))
        }
    }
}
