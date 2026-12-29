/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.network.ApiError

data class ProjectDetailsUiState(
    val projectId: String,
    val project: ProjectDetails? = null,
    val permissions: ProjectPermissions = ProjectPermissions(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val materialRequests: List<MaterialRequest> = emptyList(),
    val materialsTotalCount: Long = 0L,
    val isLoadingMaterials: Boolean = false,
    val materialsError: ApiError? = null,
    val materialDraft: MaterialRequestDraftState = MaterialRequestDraftState(),
    val comments: List<ProjectComment> = emptyList(),
    val commentsTotalCount: Long = 0L,
    val isLoadingComments: Boolean = false,
    val commentsError: ApiError? = null,
    val commentDraft: CommentDraftState = CommentDraftState(),
    val attachments: List<AttachmentItem> = emptyList(),
    val attachmentsTotalCount: Long = 0L,
    val isLoadingAttachments: Boolean = false,
    val attachmentsError: ApiError? = null,
    val isUploadingAttachment: Boolean = false
)
