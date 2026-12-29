/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.domain.ProjectDetailsUiState
import pl.kamilbaziak.justdoneit.domain.StagePermissions
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class ProjectDetailScreenUiState(
    val details: ProjectDetailsUiState,
    val selectedTab: ProjectDetailTab = ProjectDetailTab.STAGE,
    val newToolInput: String = "",
    val toolValidationError: UiText? = null,
    val isReportMaterialSheetVisible: Boolean = false,
    val materialValidationError: UiText? = null,
    val commentValidationError: UiText? = null,
    val pendingAttachmentUploadType: AttachmentType? = null,
    val openingAttachmentId: String? = null,
    val pendingDeleteAttachment: AttachmentItem? = null,
    val pendingUnassignAssignment: StageAssignment? = null,
    val photoPreviewAttachment: AttachmentItem? = null,
    val isFilePickerSupported: Boolean = false,
    val completeStageSheet: CompleteStageSheetState = CompleteStageSheetState(),
    val editProjectSheet: EditProjectSheetState = EditProjectSheetState(),
    val assignWorkersSheet: AssignWorkersSheetState = AssignWorkersSheetState(),
    val statusReasonSheet: StatusReasonSheetState = StatusReasonSheetState(),
    val closeProjectDialog: CloseProjectDialogState = CloseProjectDialogState()
) {
    val mainStage: StageDetails?
        get() = details.project?.mainStage

    val mainStagePermissions: StagePermissions
        get() = mainStage?.let { details.permissions.forStage(it.id) } ?: StagePermissions()

    val openMaterialRequestsCount: Int
        get() = details.materialRequests.count { it.status != MaterialRequestStatus.RESOLVED }

    val pdfAttachments: List<AttachmentItem>
        get() = details.attachments.filterNot { it.mimeType.startsWith("image/", ignoreCase = true) }

    val photoAttachments: List<AttachmentItem>
        get() = details.attachments.filter { it.mimeType.startsWith("image/", ignoreCase = true) }
}
