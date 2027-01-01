/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_back
import justdoneit.shared.generated.resources.common_more_actions
import justdoneit.shared.generated.resources.project_detail_menu_close
import justdoneit.shared.generated.resources.project_detail_menu_edit
import justdoneit.shared.generated.resources.project_detail_menu_mark_delayed
import justdoneit.shared.generated.resources.project_detail_menu_reopen
import justdoneit.shared.generated.resources.project_detail_menu_resume
import justdoneit.shared.generated.resources.project_detail_tab_attachments
import justdoneit.shared.generated.resources.project_detail_tab_comments
import justdoneit.shared.generated.resources.project_detail_tab_count_format
import justdoneit.shared.generated.resources.project_detail_tab_materials
import justdoneit.shared.generated.resources.project_detail_tab_stage
import justdoneit.shared.generated.resources.project_detail_title_fallback
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveBottomSnackbarHost
import pl.kamilbaziak.justdoneit.ui.platform.enableTestTagsAsResourceId
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailTab
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    uiState: ProjectDetailScreenUiState,
    snackbarHostState: SnackbarHostState,
    attachmentUrlProvider: (String) -> String,
    onBackClick: () -> Unit,
    onRefreshAll: () -> Unit,
    onRefreshTab: (ProjectDetailTab) -> Unit,
    onTabSelected: (ProjectDetailTab) -> Unit,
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
    onReportMaterialClick: () -> Unit,
    onUpdateMaterialStatusClick: (MaterialRequest, MaterialRequestStatus) -> Unit,
    onUploadAttachmentClick: (AttachmentType) -> Unit,
    onOpenAttachmentClick: (AttachmentItem) -> Unit,
    onDeleteAttachmentClick: (AttachmentItem) -> Unit,
    onCommentDraftChanged: (String) -> Unit,
    onSubmitCommentClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val extendedColors = JustDoneItTheme.extendedColors
    val details = uiState.details
    val project = details.project
    val permissions = details.permissions

    var menuExpanded by remember { mutableStateOf(false) }
    val showOverflowMenu = project != null && !permissions.isReadOnly && (
        permissions.canEditProject ||
            permissions.canMarkDelayed ||
            permissions.canResumeFromDelayed ||
            permissions.canReopenCompleted ||
            permissions.canCloseProject
        )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        snackbarHost = { AdaptiveBottomSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = project?.title ?: stringResource(Res.string.project_detail_title_fallback),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.common_back)
                        )
                    }
                },
                actions = {
                    if (showOverflowMenu) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag(UiTestTags.PROJECT_DETAIL_OVERFLOW_MENU)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(Res.string.common_more_actions)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                modifier = Modifier.enableTestTagsAsResourceId()
                            ) {
                                if (permissions.canEditProject) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.project_detail_menu_edit)) },
                                        onClick = {
                                            menuExpanded = false
                                            onEditProjectClick()
                                        }
                                    )
                                }
                                if (permissions.canMarkDelayed) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.project_detail_menu_mark_delayed)) },
                                        onClick = {
                                            menuExpanded = false
                                            onStatusActionClick(ProjectStatusAction.MARK_DELAYED)
                                        }
                                    )
                                }
                                if (permissions.canResumeFromDelayed) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.project_detail_menu_resume)) },
                                        onClick = {
                                            menuExpanded = false
                                            onStatusActionClick(ProjectStatusAction.RESUME_FROM_DELAYED)
                                        }
                                    )
                                }
                                if (permissions.canReopenCompleted) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.project_detail_menu_reopen)) },
                                        onClick = {
                                            menuExpanded = false
                                            onStatusActionClick(ProjectStatusAction.REOPEN_COMPLETED)
                                        }
                                    )
                                }
                                if (permissions.canCloseProject) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(Res.string.project_detail_menu_close),
                                                color = colors.error
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onCloseProjectClick()
                                        },
                                        modifier = Modifier.testTag(UiTestTags.PROJECT_DETAIL_MENU_CLOSE)
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                details.isLoading && project == null -> {
                    CardListSkeleton()
                }

                details.error != null && project == null -> {
                    ErrorStateCard(
                        message = details.error.toUiText().asString(),
                        onRetryClick = onRefreshAll
                    )
                }

                project != null -> {
                    var headerMaxHeightPx by remember { mutableIntStateOf(0) }
                    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
                    val collapsibleHeaderConnection = remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (headerMaxHeightPx <= 0 || available.y >= 0f) return Offset.Zero
                                val previousOffset = headerOffsetPx
                                val nextOffset = (previousOffset + available.y).coerceIn(
                                    minimumValue = -headerMaxHeightPx.toFloat(),
                                    maximumValue = 0f
                                )
                                headerOffsetPx = nextOffset
                                return Offset(0f, nextOffset - previousOffset)
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset {
                                if (headerMaxHeightPx <= 0 || available.y <= 0f) return Offset.Zero
                                val previousOffset = headerOffsetPx
                                val nextOffset = (previousOffset + available.y).coerceIn(
                                    minimumValue = -headerMaxHeightPx.toFloat(),
                                    maximumValue = 0f
                                )
                                headerOffsetPx = nextOffset
                                return Offset(0f, nextOffset - previousOffset)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(collapsibleHeaderConnection)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    if (headerMaxHeightPx != placeable.height) {
                                        headerMaxHeightPx = placeable.height
                                        headerOffsetPx = headerOffsetPx.coerceIn(
                                            minimumValue = -placeable.height.toFloat(),
                                            maximumValue = 0f
                                        )
                                    }
                                    val visibleHeight = (placeable.height + headerOffsetPx.roundToInt())
                                        .coerceAtLeast(0)
                                    layout(placeable.width, visibleHeight) {
                                        placeable.placeRelative(0, headerOffsetPx.roundToInt())
                                    }
                                }
                                .onSizeChanged { size ->
                                    if (size.height > 0) {
                                        headerMaxHeightPx = size.height
                                    }
                                }
                        ) {
                            ProjectDetailHeader(project = project)
                        }

                        val tabs = ProjectDetailTab.entries
                        val selectedIndex = tabs.indexOf(uiState.selectedTab).coerceAtLeast(0)
                        val openMaterials = uiState.openMaterialRequestsCount
                        val attachmentsCount = details.attachmentsTotalCount.toInt()
                        val commentsCount = details.commentsTotalCount.toInt()

                        PrimaryTabRow(
                            selectedTabIndex = selectedIndex,
                            containerColor = colors.background,
                            contentColor = colors.primary,
                            divider = { HorizontalDivider(color = colors.outlineVariant) }
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val detailTabTag = when (tab) {
                                    ProjectDetailTab.STAGE -> UiTestTags.PROJECT_DETAIL_TAB_STAGE
                                    ProjectDetailTab.MATERIALS -> UiTestTags.PROJECT_DETAIL_TAB_MATERIALS
                                    ProjectDetailTab.ATTACHMENTS -> UiTestTags.PROJECT_DETAIL_TAB_ATTACHMENTS
                                    ProjectDetailTab.COMMENTS -> UiTestTags.PROJECT_DETAIL_TAB_COMMENTS
                                }
                                Tab(
                                    selected = index == selectedIndex,
                                    onClick = { onTabSelected(tab) },
                                    modifier = Modifier.testTag(detailTabTag),
                                    text = {
                                        when (tab) {
                                            ProjectDetailTab.STAGE -> Text(
                                                text = stringResource(Res.string.project_detail_tab_stage),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            ProjectDetailTab.MATERIALS -> Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.project_detail_tab_materials),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (openMaterials > 0) {
                                                    Badge(
                                                        containerColor = extendedColors.materialOpen.content,
                                                        contentColor = colors.onPrimary
                                                    ) {
                                                        Text(
                                                            text = openMaterials.toString(),
                                                            style = MaterialTheme.typography.labelSmall.tabular()
                                                        )
                                                    }
                                                }
                                            }

                                            ProjectDetailTab.ATTACHMENTS -> {
                                                val base = stringResource(Res.string.project_detail_tab_attachments)
                                                val label = if (attachmentsCount > 0) {
                                                    stringResource(Res.string.project_detail_tab_count_format, base, attachmentsCount)
                                                } else {
                                                    base
                                                }
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            ProjectDetailTab.COMMENTS -> {
                                                val base = stringResource(Res.string.project_detail_tab_comments)
                                                val label = if (commentsCount > 0) {
                                                    stringResource(Res.string.project_detail_tab_count_format, base, commentsCount)
                                                } else {
                                                    base
                                                }
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        PullToRefreshBox(
                            isRefreshing = details.isLoading,
                            onRefresh = onRefreshAll,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (uiState.selectedTab) {
                                ProjectDetailTab.STAGE -> StageTab(
                                    uiState = uiState,
                                    onClaimClick = onClaimClick,
                                    onStartClick = onStartClick,
                                    onCompleteClick = onCompleteClick,
                                    onNewToolInputChanged = onNewToolInputChanged,
                                    onAddToolClick = onAddToolClick,
                                    onRemoveToolClick = onRemoveToolClick,
                                    onAssignWorkersClick = onAssignWorkersClick,
                                    onUnassignWorkerClick = onUnassignWorkerClick,
                                    onEditProjectClick = onEditProjectClick,
                                    onStatusActionClick = onStatusActionClick,
                                    onCloseProjectClick = onCloseProjectClick
                                )

                                ProjectDetailTab.MATERIALS -> MaterialsTab(
                                    uiState = uiState,
                                    onReportClick = onReportMaterialClick,
                                    onRetryLoadClick = { onRefreshTab(ProjectDetailTab.MATERIALS) },
                                    onUpdateStatusClick = onUpdateMaterialStatusClick
                                )

                                ProjectDetailTab.ATTACHMENTS -> AttachmentsTab(
                                    uiState = uiState,
                                    attachmentUrlProvider = attachmentUrlProvider,
                                    onUploadClick = onUploadAttachmentClick,
                                    onOpenAttachmentClick = onOpenAttachmentClick,
                                    onDeleteAttachmentClick = onDeleteAttachmentClick,
                                    onRetryLoadClick = { onRefreshTab(ProjectDetailTab.ATTACHMENTS) }
                                )

                                ProjectDetailTab.COMMENTS -> CommentsTab(
                                    uiState = uiState,
                                    onCommentDraftChanged = onCommentDraftChanged,
                                    onSubmitCommentClick = onSubmitCommentClick,
                                    onRetryLoadClick = { onRefreshTab(ProjectDetailTab.COMMENTS) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ProjectDetailScreenPreview() {
    JustDoneItTheme {
        ProjectDetailScreen(
            uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
            snackbarHostState = remember { SnackbarHostState() },
            attachmentUrlProvider = { "" },
            onBackClick = {},
            onRefreshAll = {},
            onRefreshTab = {},
            onTabSelected = {},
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
}
