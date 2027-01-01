/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.ProjectDetailScreen
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailTab

@Composable
internal fun RenderProjectDetailForTest(
    uiState: ProjectDetailScreenUiState,
    onTabSelected: (ProjectDetailTab) -> Unit = {}
) {
    ProjectDetailScreen(
        uiState = uiState,
        snackbarHostState = remember { SnackbarHostState() },
        attachmentUrlProvider = { "" },
        onBackClick = {},
        onRefreshAll = {},
        onRefreshTab = {},
        onTabSelected = onTabSelected,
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
        onCloseProjectClick = {},
        onReportMaterialClick = {},
        onUpdateMaterialStatusClick = { _, _ -> },
        onUploadAttachmentClick = {},
        onOpenAttachmentClick = {},
        onDeleteAttachmentClick = {},
        onCommentDraftChanged = {},
        onSubmitCommentClick = {}
    )
}
