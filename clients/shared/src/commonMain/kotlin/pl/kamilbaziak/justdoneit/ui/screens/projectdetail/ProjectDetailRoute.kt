/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_delete
import justdoneit.shared.generated.resources.confirm_delete_attachment_body
import justdoneit.shared.generated.resources.confirm_delete_attachment_title
import justdoneit.shared.generated.resources.confirm_unassign_worker_action
import justdoneit.shared.generated.resources.confirm_unassign_worker_body
import justdoneit.shared.generated.resources.confirm_unassign_worker_title
import justdoneit.shared.generated.resources.project_detail_unknown_person
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pl.kamilbaziak.justdoneit.ui.common.resolveString
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentImageLoaderHolder
import pl.kamilbaziak.justdoneit.ui.platform.LocalAttachmentImageLoader
import pl.kamilbaziak.justdoneit.ui.platform.MAX_ATTACHMENT_SIZE_BYTES
import pl.kamilbaziak.justdoneit.ui.platform.rememberAttachmentFilePicker
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectDetailViewModel

@Composable
fun ProjectDetailRoute(
    projectId: String,
    onBackClick: () -> Unit,
    onProjectMutated: () -> Unit
) {
    val viewModel: ProjectDetailViewModel = koinViewModel(key = "project-detail-$projectId") {
        parametersOf(projectId)
    }
    val imageLoaderHolder: AttachmentImageLoaderHolder = koinInject()
    val platformContext = LocalPlatformContext.current
    val imageLoader = remember(imageLoaderHolder, platformContext) {
        imageLoaderHolder.getOrCreate(platformContext)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnProjectMutated by rememberUpdatedState(onProjectMutated)

    val filePicker = rememberAttachmentFilePicker(
        maxBytes = MAX_ATTACHMENT_SIZE_BYTES,
        onResult = viewModel::handleAttachmentPickResult
    )

    LaunchedEffect(viewModel) {
        launch {
            viewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(
                    message = event.message.resolveString(),
                    tone = event.tone
                )
            }
        }
        launch {
            viewModel.projectMutatedEvents.collect {
                currentOnProjectMutated()
            }
        }
    }

    CompositionLocalProvider(LocalAttachmentImageLoader provides imageLoader) {
        ProjectDetailScreen(
            uiState = uiState,
            snackbarHostState = snackbarHostState,
            attachmentUrlProvider = viewModel::attachmentContentUrl,
            onBackClick = onBackClick,
            onRefreshAll = viewModel::refreshAll,
            onRefreshTab = viewModel::refreshTab,
            onTabSelected = viewModel::selectTab,
            onClaimClick = viewModel::claimMainStage,
            onStartClick = viewModel::startMainStage,
            onCompleteClick = viewModel::openCompleteStageSheet,
            onNewToolInputChanged = viewModel::onNewToolInputChanged,
            onAddToolClick = viewModel::addToolToBring,
            onRemoveToolClick = viewModel::removeToolToBring,
            onAssignWorkersClick = viewModel::openAssignWorkersSheet,
            onUnassignWorkerClick = viewModel::requestUnassignWorker,
            onEditProjectClick = viewModel::openEditProjectSheet,
            onStatusActionClick = viewModel::openStatusReasonSheet,
            onCloseProjectClick = viewModel::openCloseProjectDialog,
            onReportMaterialClick = viewModel::openReportMaterialSheet,
            onUpdateMaterialStatusClick = viewModel::updateMaterialRequestStatus,
            onUploadAttachmentClick = { type ->
                val mimeTypes = viewModel.prepareAttachmentPick(type)
                if (mimeTypes != null) {
                    filePicker.launch(mimeTypes)
                }
            },
            onOpenAttachmentClick = viewModel::openAttachment,
            onDeleteAttachmentClick = viewModel::requestDeleteAttachment,
            onCommentDraftChanged = viewModel::onCommentDraftChanged,
            onSubmitCommentClick = viewModel::submitComment
        )

        CompleteStageSheet(
            state = uiState.completeStageSheet,
            onSummaryChanged = viewModel::onCompleteStageSummaryChanged,
            onSubmit = viewModel::submitCompleteStage,
            onDismiss = viewModel::dismissCompleteStageSheet
        )

        ReportMaterialSheet(
            isVisible = uiState.isReportMaterialSheetVisible,
            draft = uiState.details.materialDraft,
            validationError = uiState.materialValidationError,
            onItemNameChanged = viewModel::onMaterialItemNameChanged,
            onQuantityNoteChanged = viewModel::onMaterialQuantityNoteChanged,
            onSubmit = viewModel::submitMaterialRequest,
            onDismiss = viewModel::dismissReportMaterialSheet
        )

        AssignWorkersSheet(
            state = uiState.assignWorkersSheet,
            onToggleWorker = viewModel::toggleWorkerSelection,
            onSubmit = viewModel::submitAssignWorkers,
            onDismiss = viewModel::dismissAssignWorkersSheet
        )

        EditProjectSheet(
            state = uiState.editProjectSheet,
            currentSupervisorName = uiState.details.project?.supervisorFullName?.takeIf { it.isNotBlank() }
                ?: stringResource(Res.string.project_detail_unknown_person),
            onTitleChanged = viewModel::onEditTitleChanged,
            onAddressChanged = viewModel::onEditAddressChanged,
            onDescriptionChanged = viewModel::onEditDescriptionChanged,
            onSupervisorSelected = viewModel::onEditSupervisorSelected,
            onStartDateChanged = viewModel::onEditStartDateChanged,
            onPlannedEndDateChanged = viewModel::onEditPlannedEndDateChanged,
            onSubmit = viewModel::submitEditProject,
            onDismiss = viewModel::dismissEditProjectSheet
        )

        StatusReasonSheet(
            state = uiState.statusReasonSheet,
            onReasonChanged = viewModel::onStatusReasonChanged,
            onSubmit = viewModel::submitStatusReason,
            onDismiss = viewModel::dismissStatusReasonSheet
        )

        CloseProjectDialog(
            state = uiState.closeProjectDialog,
            onReasonChanged = viewModel::onClosureReasonChanged,
            onConfirm = viewModel::submitCloseProject,
            onDismiss = viewModel::dismissCloseProjectDialog
        )

        uiState.photoPreviewAttachment?.let { attachment ->
            PhotoAttachmentPreviewDialog(
                attachment = attachment,
                imageUrl = viewModel.attachmentContentUrl(attachment.id),
                isOpeningExternal = uiState.openingAttachmentId == attachment.id,
                onOpenExternalClick = { viewModel.openAttachmentExternally(attachment) },
                onDismiss = viewModel::dismissPhotoPreview
            )
        }

        uiState.pendingDeleteAttachment?.let { attachment ->
            ConfirmProjectActionDialog(
                title = stringResource(Res.string.confirm_delete_attachment_title),
                body = stringResource(Res.string.confirm_delete_attachment_body, attachment.fileName),
                confirmLabel = stringResource(Res.string.common_delete),
                onConfirm = viewModel::confirmDeleteAttachment,
                onDismiss = viewModel::dismissDeleteAttachmentDialog
            )
        }

        uiState.pendingUnassignAssignment?.let { assignment ->
            val workerName = assignment.userFullName?.takeIf { it.isNotBlank() }
                ?: stringResource(Res.string.project_detail_unknown_person)
            ConfirmProjectActionDialog(
                title = stringResource(Res.string.confirm_unassign_worker_title),
                body = stringResource(Res.string.confirm_unassign_worker_body, workerName),
                confirmLabel = stringResource(Res.string.confirm_unassign_worker_action),
                onConfirm = viewModel::confirmUnassignWorker,
                onDismiss = viewModel::dismissUnassignWorkerDialog
            )
        }
    }
}
