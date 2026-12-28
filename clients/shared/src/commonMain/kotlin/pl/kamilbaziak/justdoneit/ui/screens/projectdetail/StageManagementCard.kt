package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.stage_manage_close_button
import justdoneit.shared.generated.resources.stage_manage_edit_button
import justdoneit.shared.generated.resources.stage_manage_mark_delayed_button
import justdoneit.shared.generated.resources.stage_manage_reopen_button
import justdoneit.shared.generated.resources.stage_manage_resume_button
import justdoneit.shared.generated.resources.stage_section_management
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.ProjectPermissions
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StageManagementCard(
    permissions: ProjectPermissions,
    isMutating: Boolean,
    onEditProjectClick: () -> Unit,
    onStatusActionClick: (ProjectStatusAction) -> Unit,
    onCloseProjectClick: () -> Unit,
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
                text = stringResource(Res.string.stage_section_management),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )

            if (permissions.canEditProject) {
                OutlinedButton(
                    onClick = onEditProjectClick,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.stage_manage_edit_button),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (permissions.canMarkDelayed) {
                OutlinedButton(
                    onClick = { onStatusActionClick(ProjectStatusAction.MARK_DELAYED) },
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = JustDoneItTheme.extendedColors.statusDelayed.content
                    ),
                    border = BorderStroke(1.dp, JustDoneItTheme.extendedColors.statusDelayed.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.stage_manage_mark_delayed_button),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (permissions.canResumeFromDelayed) {
                OutlinedButton(
                    onClick = { onStatusActionClick(ProjectStatusAction.RESUME_FROM_DELAYED) },
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.stage_manage_resume_button),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (permissions.canReopenCompleted) {
                OutlinedButton(
                    onClick = { onStatusActionClick(ProjectStatusAction.REOPEN_COMPLETED) },
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.stage_manage_reopen_button),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (permissions.canCloseProject) {
                Button(
                    onClick = onCloseProjectClick,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.stage_manage_close_button),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun StageManagementCardLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageManagementCard(
                permissions = ProjectDetailPreviewFixtures.sampleManagerPermissions,
                isMutating = false,
                onEditProjectClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun StageManagementCardDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageManagementCard(
                permissions = ProjectDetailPreviewFixtures.sampleManagerPermissions,
                isMutating = false,
                onEditProjectClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
