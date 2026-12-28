package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun StageTab(
    uiState: ProjectDetailScreenUiState,
    onClaimClick: () -> Unit,
    onStartClick: () -> Unit,
    onCompleteClick: () -> Unit,
    onNewToolInputChanged: (String) -> Unit,
    onAddToolClick: () -> Unit,
    onRemoveToolClick: (Int) -> Unit,
    onAssignWorkersClick: () -> Unit,
    onUnassignWorkerClick: (StageAssignment) -> Unit,
    onEditProjectClick: () -> Unit,
    onStatusActionClick: (ProjectStatusAction) -> Unit,
    onCloseProjectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = uiState.details.project ?: return
    val stage = uiState.mainStage
    val permissions = uiState.details.permissions
    val stagePermissions = uiState.mainStagePermissions
    val isMutating = uiState.details.isMutating
    val listState = rememberLazyListState()
    val showTopDivider by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    val hasPrimaryAction = (!permissions.isReadOnly && (
        stagePermissions.canClaim || stagePermissions.canStart || stagePermissions.canComplete
        )) || permissions.canReopenCompleted || permissions.canCloseProject

    val hasManagementActions = !permissions.isReadOnly && (
        permissions.canEditProject ||
            permissions.canMarkDelayed ||
            permissions.canResumeFromDelayed ||
            permissions.canReopenCompleted ||
            permissions.canCloseProject
        )

    Column(modifier = modifier.fillMaxSize()) {
        if (showTopDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (hasPrimaryAction) {
                item(key = "primary-stage-cta", contentType = "cta") {
                    StagePrimaryActionButton(
                        permissions = permissions,
                        stagePermissions = stagePermissions,
                        isMutating = isMutating,
                        onClaimClick = onClaimClick,
                        onStartClick = onStartClick,
                        onCompleteClick = onCompleteClick,
                        onStatusActionClick = onStatusActionClick,
                        onCloseProjectClick = onCloseProjectClick
                    )
                }
            }

            item(key = "overview-card", contentType = "card") {
                StageOverviewCard(project = project, stage = stage)
            }

            if (stage != null) {
                item(key = "tools-card", contentType = "card") {
                    StageToolsCard(
                        toolsToBring = stage.toolsToBring,
                        canEditStage = stagePermissions.canEditStage,
                        isMutating = isMutating,
                        newToolInput = uiState.newToolInput,
                        toolValidationError = uiState.toolValidationError,
                        onNewToolInputChanged = onNewToolInputChanged,
                        onAddToolClick = onAddToolClick,
                        onRemoveToolClick = onRemoveToolClick
                    )
                }

                item(key = "assignments-card", contentType = "card") {
                    StageAssignmentsCard(
                        assignments = stage.assignments,
                        canManageAssignments = stagePermissions.canManageAssignments,
                        isMutating = isMutating,
                        onAssignWorkersClick = onAssignWorkersClick,
                        onUnassignWorkerClick = onUnassignWorkerClick
                    )
                }
            }

            if (hasManagementActions) {
                item(key = "management-card", contentType = "card") {
                    StageManagementCard(
                        permissions = permissions,
                        isMutating = isMutating,
                        onEditProjectClick = onEditProjectClick,
                        onStatusActionClick = onStatusActionClick,
                        onCloseProjectClick = onCloseProjectClick
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun StageTabLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                onClaimClick = {},
                onStartClick = {},
                onCompleteClick = {},
                onNewToolInputChanged = {},
                onAddToolClick = {},
                onRemoveToolClick = {},
                onAssignWorkersClick = {},
                onUnassignWorkerClick = {},
                onEditProjectClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun StageTabDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StageTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                onClaimClick = {},
                onStartClick = {},
                onCompleteClick = {},
                onNewToolInputChanged = {},
                onAddToolClick = {},
                onRemoveToolClick = {},
                onAssignWorkersClick = {},
                onUnassignWorkerClick = {},
                onEditProjectClick = {},
                onStatusActionClick = {},
                onCloseProjectClick = {}
            )
        }
    }
}
