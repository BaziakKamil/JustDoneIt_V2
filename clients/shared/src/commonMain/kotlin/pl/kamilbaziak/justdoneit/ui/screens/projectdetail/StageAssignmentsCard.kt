package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.project_detail_unknown_person
import justdoneit.shared.generated.resources.stage_assign_button
import justdoneit.shared.generated.resources.stage_assignment_source_assigned
import justdoneit.shared.generated.resources.stage_assignment_source_claimed
import justdoneit.shared.generated.resources.stage_assignments_empty
import justdoneit.shared.generated.resources.stage_section_assignments
import justdoneit.shared.generated.resources.stage_unassign_description
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StageAssignmentsCard(
    assignments: List<StageAssignment>,
    canManageAssignments: Boolean,
    isMutating: Boolean,
    onAssignWorkersClick: () -> Unit,
    onUnassignWorkerClick: (StageAssignment) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val activeAssignments = remember(assignments) {
        assignments.filter { it.isActive }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.stage_section_assignments),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (canManageAssignments) {
                    OutlinedButton(
                        onClick = onAssignWorkersClick,
                        enabled = !isMutating,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(Res.string.stage_assign_button),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }

            if (activeAssignments.isEmpty()) {
                Text(
                    text = stringResource(Res.string.stage_assignments_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            } else {
                val unknownPerson = stringResource(Res.string.project_detail_unknown_person)
                activeAssignments.forEachIndexed { index, assignment ->
                    if (index > 0) {
                        HorizontalDivider(color = colors.outlineVariant)
                    }
                    val displayName = assignment.userFullName?.takeIf { it.isNotBlank() }
                        ?: unknownPerson
                    val sourceLabel = stringResource(
                        if (assignment.assignmentSource == AssignmentSource.SELF_CLAIMED) {
                            Res.string.stage_assignment_source_claimed
                        } else {
                            Res.string.stage_assignment_source_assigned
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface
                            )
                            val subtitle = listOfNotNull(
                                assignment.userSpecialization?.takeIf { it.isNotBlank() },
                                sourceLabel
                            ).joinToString(" · ")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        }

                        if (canManageAssignments) {
                            IconButton(
                                onClick = { onUnassignWorkerClick(assignment) },
                                enabled = !isMutating,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonRemove,
                                    contentDescription = stringResource(
                                        Res.string.stage_unassign_description,
                                        displayName
                                    ),
                                    tint = colors.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun StageAssignmentsCardLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageAssignmentsCard(
                assignments = listOf(ProjectDetailPreviewFixtures.sampleAssignment),
                canManageAssignments = true,
                isMutating = false,
                onAssignWorkersClick = {},
                onUnassignWorkerClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun StageAssignmentsCardDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageAssignmentsCard(
                assignments = emptyList(),
                canManageAssignments = false,
                isMutating = false,
                onAssignWorkersClick = {},
                onUnassignWorkerClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
