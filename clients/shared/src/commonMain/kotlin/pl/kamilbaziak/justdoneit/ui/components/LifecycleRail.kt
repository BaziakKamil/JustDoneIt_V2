package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.lifecycle_accessibility_summary
import justdoneit.shared.generated.resources.lifecycle_delayed_banner
import justdoneit.shared.generated.resources.lifecycle_step_closed
import justdoneit.shared.generated.resources.lifecycle_step_completed
import justdoneit.shared.generated.resources.lifecycle_step_in_progress
import justdoneit.shared.generated.resources.lifecycle_step_planned
import justdoneit.shared.generated.resources.project_status_closed
import justdoneit.shared.generated.resources.project_status_completed
import justdoneit.shared.generated.resources.project_status_delayed
import justdoneit.shared.generated.resources.project_status_in_progress
import justdoneit.shared.generated.resources.project_status_planned
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

private data class LifecycleStepDefinition(
    val status: ProjectStatus,
    val labelRes: StringResource
)

private val lifecycleSteps = listOf(
    LifecycleStepDefinition(ProjectStatus.PLANNED, Res.string.lifecycle_step_planned),
    LifecycleStepDefinition(ProjectStatus.IN_PROGRESS, Res.string.lifecycle_step_in_progress),
    LifecycleStepDefinition(ProjectStatus.COMPLETED, Res.string.lifecycle_step_completed),
    LifecycleStepDefinition(ProjectStatus.CLOSED, Res.string.lifecycle_step_closed)
)

/**
 * Signature Move: 4-step horizontal lifecycle rail (`Planowany -> W toku -> Do odbioru -> Zamknięty`)
 * with an explicit crimson warning strip when the project is [ProjectStatus.DELAYED].
 */
@Composable
fun LifecycleRail(
    status: ProjectStatus,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val extendedColors = JustDoneItTheme.extendedColors
    val isDelayed = status == ProjectStatus.DELAYED
    val activeStepIndex = when (status) {
        ProjectStatus.PLANNED -> 0
        ProjectStatus.IN_PROGRESS, ProjectStatus.DELAYED -> 1
        ProjectStatus.COMPLETED -> 2
        ProjectStatus.CLOSED -> 3
    }
    val statusLabel = stringResource(
        when (status) {
            ProjectStatus.PLANNED -> Res.string.project_status_planned
            ProjectStatus.IN_PROGRESS -> Res.string.project_status_in_progress
            ProjectStatus.DELAYED -> Res.string.project_status_delayed
            ProjectStatus.COMPLETED -> Res.string.project_status_completed
            ProjectStatus.CLOSED -> Res.string.project_status_closed
        }
    )
    val accessibilityText = stringResource(Res.string.lifecycle_accessibility_summary, statusLabel)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityText
            },
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top
            ) {
                lifecycleSteps.forEachIndexed { index, step ->
                    val isDone = index < activeStepIndex ||
                        (status == ProjectStatus.CLOSED && index == activeStepIndex)
                    val isCurrent = index == activeStepIndex && status != ProjectStatus.CLOSED
                    val barColor = when {
                        isDelayed && isCurrent -> extendedColors.statusDelayed.content
                        isDone -> extendedColors.statusCompleted.content
                        isCurrent -> extendedColors.accentMuted
                        else -> colors.surfaceVariant
                    }
                    val dotBg = when {
                        isDelayed && isCurrent -> extendedColors.statusDelayed.container
                        isDone -> extendedColors.statusCompleted.container
                        isCurrent -> extendedColors.accentMutedContainer
                        else -> colors.surfaceVariant
                    }
                    val dotContent = when {
                        isDelayed && isCurrent -> extendedColors.statusDelayed.content
                        isDone -> extendedColors.statusCompleted.content
                        isCurrent -> extendedColors.accentMuted
                        else -> colors.onSurfaceVariant
                    }
                    val dotBorder = when {
                        isDelayed && isCurrent -> extendedColors.statusDelayed.border
                        isDone -> extendedColors.statusCompleted.border
                        isCurrent -> extendedColors.accentMuted
                        else -> colors.outlineVariant
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(barColor)
                        )
                        Surface(
                            modifier = Modifier.size(20.dp),
                            shape = CircleShape,
                            color = dotBg,
                            border = BorderStroke(1.dp, dotBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    step.status == ProjectStatus.CLOSED && status == ProjectStatus.CLOSED -> Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = dotContent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    isDelayed && isCurrent -> Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = dotContent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    isDone -> Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = dotContent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    else -> Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(dotContent)
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(step.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrent || isDone) colors.onSurface else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isDelayed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = extendedColors.statusDelayed.container,
                    border = BorderStroke(1.dp, extendedColors.statusDelayed.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = extendedColors.statusDelayed.content,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(Res.string.lifecycle_delayed_banner),
                            style = MaterialTheme.typography.labelMedium,
                            color = extendedColors.statusDelayed.content
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun LifecycleRailLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LifecycleRail(status = ProjectStatus.IN_PROGRESS)
            LifecycleRail(status = ProjectStatus.DELAYED)
        }
    }
}

@Preview
@Composable
private fun LifecycleRailDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LifecycleRail(status = ProjectStatus.COMPLETED)
                LifecycleRail(status = ProjectStatus.CLOSED)
            }
        }
    }
}
