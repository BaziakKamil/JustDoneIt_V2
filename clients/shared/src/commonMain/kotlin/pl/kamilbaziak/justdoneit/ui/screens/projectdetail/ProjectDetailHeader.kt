package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.project_detail_dates_range
import justdoneit.shared.generated.resources.project_detail_end_date_label
import justdoneit.shared.generated.resources.project_detail_start_date_label
import justdoneit.shared.generated.resources.project_detail_supervisor_label
import justdoneit.shared.generated.resources.project_detail_unknown_person
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.ui.common.formatIsoDateToPolish
import pl.kamilbaziak.justdoneit.ui.components.ClosedArchiveBanner
import pl.kamilbaziak.justdoneit.ui.components.LifecycleRail
import pl.kamilbaziak.justdoneit.ui.components.ProjectStatusPill
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun ProjectDetailHeader(
    project: ProjectDetails,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val startLabel = formatIsoDateToPolish(project.startDate)
    val endLabel = formatIsoDateToPolish(project.plannedEndDate)
    val supervisorDisplay = project.supervisorFullName?.takeIf { it.isNotBlank() }
        ?: stringResource(Res.string.project_detail_unknown_person)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (project.isClosed) {
            ClosedArchiveBanner(
                closureReason = project.closureReason,
                closedAt = project.closedAt,
                closedByFullName = project.closedByFullName
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                ProjectStatusPill(status = project.status)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = project.address,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(Res.string.project_detail_supervisor_label, supervisorDisplay),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }

            if (startLabel != null || endLabel != null) {
                val dateText = when {
                    startLabel != null && endLabel != null ->
                        stringResource(Res.string.project_detail_dates_range, startLabel, endLabel)
                    startLabel != null ->
                        stringResource(Res.string.project_detail_start_date_label, startLabel)
                    else ->
                        stringResource(Res.string.project_detail_end_date_label, endLabel.orEmpty())
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        LifecycleRail(status = project.status)
    }
}

@Preview
@Composable
private fun ProjectDetailHeaderLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ProjectDetailHeader(project = ProjectDetailPreviewFixtures.sampleProject)
        }
    }
}

@Preview
@Composable
private fun ProjectDetailHeaderDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ProjectDetailHeader(project = ProjectDetailPreviewFixtures.sampleClosedProject)
        }
    }
}
