/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.project_status_closed
import justdoneit.shared.generated.resources.project_status_completed
import justdoneit.shared.generated.resources.project_status_delayed
import justdoneit.shared.generated.resources.project_status_in_progress
import justdoneit.shared.generated.resources.project_status_planned
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun ProjectStatusPill(
    status: ProjectStatus,
    modifier: Modifier = Modifier
) {
    val extended = JustDoneItTheme.extendedColors
    val (colors, icon, labelResource) = when (status) {
        ProjectStatus.PLANNED ->
            Triple(extended.statusPlanned, Icons.Rounded.Schedule, Res.string.project_status_planned)
        ProjectStatus.IN_PROGRESS ->
            Triple(extended.statusInProgress, Icons.Rounded.PlayArrow, Res.string.project_status_in_progress)
        ProjectStatus.DELAYED ->
            Triple(extended.statusDelayed, Icons.Rounded.WarningAmber, Res.string.project_status_delayed)
        ProjectStatus.COMPLETED ->
            Triple(extended.statusCompleted, Icons.Rounded.CheckCircle, Res.string.project_status_completed)
        ProjectStatus.CLOSED ->
            Triple(extended.statusClosed, Icons.Rounded.Lock, Res.string.project_status_closed)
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
private fun ProjectStatusPillPreview() {
    JustDoneItTheme {
        Surface {
            ProjectStatusPill(
                status = ProjectStatus.IN_PROGRESS,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
