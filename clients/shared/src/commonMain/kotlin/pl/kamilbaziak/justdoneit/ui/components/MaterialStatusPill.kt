/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.material_status_open
import justdoneit.shared.generated.resources.material_status_prepared
import justdoneit.shared.generated.resources.material_status_resolved
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun MaterialStatusPill(
    status: MaterialRequestStatus,
    modifier: Modifier = Modifier
) {
    val extended = JustDoneItTheme.extendedColors
    val (colors, icon, labelResource) = when (status) {
        MaterialRequestStatus.OPEN ->
            Triple(extended.materialOpen, Icons.Rounded.WarningAmber, Res.string.material_status_open)
        MaterialRequestStatus.PREPARED ->
            Triple(extended.materialPrepared, Icons.Rounded.Inventory2, Res.string.material_status_prepared)
        MaterialRequestStatus.RESOLVED ->
            Triple(extended.materialResolved, Icons.Rounded.CheckCircle, Res.string.material_status_resolved)
    }
    StatusPillSurface(
        colors = colors,
        icon = icon,
        label = stringResource(labelResource),
        modifier = modifier
    )
}

@PreviewLightDark
@Composable
private fun MaterialStatusPillPreview() {
    JustDoneItTheme {
        Surface {
            MaterialStatusPill(
                status = MaterialRequestStatus.OPEN,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
