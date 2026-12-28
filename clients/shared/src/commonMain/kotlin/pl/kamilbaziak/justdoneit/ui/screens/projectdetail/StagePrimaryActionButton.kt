package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import justdoneit.shared.generated.resources.stage_action_claim
import justdoneit.shared.generated.resources.stage_action_close
import justdoneit.shared.generated.resources.stage_action_complete
import justdoneit.shared.generated.resources.stage_action_reopen
import justdoneit.shared.generated.resources.stage_action_start
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.ProjectPermissions
import pl.kamilbaziak.justdoneit.domain.StagePermissions
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StagePrimaryActionButton(
    permissions: ProjectPermissions,
    stagePermissions: StagePermissions,
    isMutating: Boolean,
    onClaimClick: () -> Unit,
    onStartClick: () -> Unit,
    onCompleteClick: () -> Unit,
    onStatusActionClick: (ProjectStatusAction) -> Unit,
    onCloseProjectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    when {
        !permissions.isReadOnly && stagePermissions.canClaim -> Button(
            onClick = onClaimClick,
            enabled = !isMutating,
            shape = MaterialTheme.shapes.small,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            if (isMutating) {
                CircularProgressIndicator(
                    color = colors.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Workspaces,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(Res.string.stage_action_claim),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        !permissions.isReadOnly && stagePermissions.canStart -> Button(
            onClick = onStartClick,
            enabled = !isMutating,
            shape = MaterialTheme.shapes.small,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            if (isMutating) {
                CircularProgressIndicator(
                    color = colors.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(Res.string.stage_action_start),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        !permissions.isReadOnly && stagePermissions.canComplete -> Button(
            onClick = onCompleteClick,
            enabled = !isMutating,
            shape = MaterialTheme.shapes.small,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.TaskAlt,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(Res.string.stage_action_complete),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        permissions.canReopenCompleted || permissions.canCloseProject -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (permissions.canReopenCompleted) {
                OutlinedButton(
                    onClick = { onStatusActionClick(ProjectStatusAction.REOPEN_COMPLETED) },
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.stage_action_reopen),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            if (permissions.canCloseProject) {
                Button(
                    onClick = onCloseProjectClick,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.stage_action_close),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun StagePrimaryActionButtonLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StagePrimaryActionButton(
                permissions = ProjectDetailPreviewFixtures.sampleManagerPermissions,
                stagePermissions = StagePermissions(canComplete = true),
                isMutating = false,
                onClaimClick = {},
                onStartClick = {},
                onCompleteClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun StagePrimaryActionButtonDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StagePrimaryActionButton(
                permissions = ProjectDetailPreviewFixtures.sampleManagerPermissions,
                stagePermissions = StagePermissions(canStart = true),
                isMutating = false,
                onClaimClick = {},
                onStartClick = {},
                onCompleteClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
