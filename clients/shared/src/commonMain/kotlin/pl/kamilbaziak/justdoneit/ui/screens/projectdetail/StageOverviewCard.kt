package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.stage_completed_at_label
import justdoneit.shared.generated.resources.stage_completion_summary_label
import justdoneit.shared.generated.resources.stage_description_label
import justdoneit.shared.generated.resources.stage_main_label
import justdoneit.shared.generated.resources.stage_section_overview
import justdoneit.shared.generated.resources.stage_started_at_label
import justdoneit.shared.generated.resources.stage_status_completed
import justdoneit.shared.generated.resources.stage_status_in_progress
import justdoneit.shared.generated.resources.stage_status_pending
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun StageOverviewCard(
    project: ProjectDetails,
    stage: StageDetails?,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.stage_section_overview),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )
            Text(
                text = stringResource(Res.string.stage_description_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Text(
                text = project.description,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface
            )

            if (stage != null) {
                HorizontalDivider(
                    color = colors.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                val stageStatusLabel = stringResource(
                    when (stage.status) {
                        StageStatus.PENDING -> Res.string.stage_status_pending
                        StageStatus.IN_PROGRESS -> Res.string.stage_status_in_progress
                        StageStatus.COMPLETED -> Res.string.stage_status_completed
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.stage_main_label, stage.title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, colors.outlineVariant)
                    ) {
                        Text(
                            text = stageStatusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (!stage.description.isNullOrBlank()) {
                    Text(
                        text = stage.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                if (stage.startedAt != null) {
                    Text(
                        text = stringResource(
                            Res.string.stage_started_at_label,
                            formatIsoTimestampToPolish(stage.startedAt)
                        ),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = colors.onSurfaceVariant
                    )
                }
                if (stage.completedAt != null) {
                    Text(
                        text = stringResource(
                            Res.string.stage_completed_at_label,
                            formatIsoTimestampToPolish(stage.completedAt)
                        ),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = JustDoneItTheme.extendedColors.statusCompleted.content
                    )
                }
                if (!stage.completionSummary.isNullOrBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(Res.string.stage_completion_summary_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = stage.completionSummary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun StageOverviewCardLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageOverviewCard(
                project = ProjectDetailPreviewFixtures.sampleProject,
                stage = ProjectDetailPreviewFixtures.sampleStage,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun StageOverviewCardDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageOverviewCard(
                project = ProjectDetailPreviewFixtures.sampleProject,
                stage = ProjectDetailPreviewFixtures.sampleStage,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
