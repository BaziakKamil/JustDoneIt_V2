package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.StatusColorSet
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun ProjectStatusPill(
    status: ProjectStatus,
    modifier: Modifier = Modifier
) {
    val extended = JustDoneItTheme.extendedColors
    val (colors, icon, label) = when (status) {
        ProjectStatus.PLANNED -> Triple(extended.statusPlanned, Icons.Rounded.Schedule, "Planowany")
        ProjectStatus.IN_PROGRESS -> Triple(extended.statusInProgress, Icons.Rounded.PlayArrow, "W toku")
        ProjectStatus.DELAYED -> Triple(extended.statusDelayed, Icons.Rounded.WarningAmber, "Opóźniony")
        ProjectStatus.COMPLETED -> Triple(extended.statusCompleted, Icons.Rounded.CheckCircle, "Do odbioru")
        ProjectStatus.CLOSED -> Triple(extended.statusClosed, Icons.Rounded.Lock, "Zamknięty")
    }
    StatusPillSurface(
        colors = colors,
        icon = icon,
        label = label,
        tabular = false,
        modifier = modifier
    )
}

@Composable
fun MaterialStatusPill(
    status: MaterialRequestStatus,
    modifier: Modifier = Modifier
) {
    val extended = JustDoneItTheme.extendedColors
    val (colors, icon, label) = when (status) {
        MaterialRequestStatus.OPEN -> Triple(extended.materialOpen, Icons.Rounded.WarningAmber, "Zgłoszony")
        MaterialRequestStatus.PREPARED -> Triple(extended.materialPrepared, Icons.Rounded.Inventory2, "Przygotowany")
        MaterialRequestStatus.RESOLVED -> Triple(extended.materialResolved, Icons.Rounded.CheckCircle, "Dostarczony")
    }
    StatusPillSurface(
        colors = colors,
        icon = icon,
        label = label,
        tabular = false,
        modifier = modifier
    )
}

@Composable
fun OpenMaterialsBadge(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    StatusPillSurface(
        colors = JustDoneItTheme.extendedColors.materialOpen,
        icon = Icons.Rounded.Inventory2,
        label = formatPolishMaterialCount(count),
        tabular = true,
        modifier = modifier
    )
}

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
            label = "Aktywny",
            tabular = false,
            modifier = modifier
        )
    } else {
        StatusPillSurface(
            colors = extended.statusClosed,
            icon = Icons.Rounded.Block,
            label = "Nieaktywny",
            tabular = false,
            modifier = modifier
        )
    }
}

@Composable
private fun StatusPillSurface(
    colors: StatusColorSet,
    icon: ImageVector,
    label: String,
    tabular: Boolean,
    modifier: Modifier = Modifier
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
                modifier = Modifier.size(14.dp)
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

fun formatPolishMaterialCount(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    val noun = when {
        count == 1 -> "brak"
        mod10 in 2..4 && mod100 !in 12..14 -> "braki"
        else -> "braków"
    }
    return "$count $noun"
}
