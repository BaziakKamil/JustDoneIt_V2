/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.projects_empty_active_description
import justdoneit.shared.generated.resources.projects_empty_active_title
import justdoneit.shared.generated.resources.projects_empty_closed_description
import justdoneit.shared.generated.resources.projects_empty_closed_title
import justdoneit.shared.generated.resources.projects_empty_completed_description
import justdoneit.shared.generated.resources.projects_empty_completed_title
import justdoneit.shared.generated.resources.projects_empty_go_to_pool
import justdoneit.shared.generated.resources.projects_empty_pool_description
import justdoneit.shared.generated.resources.projects_empty_pool_title
import justdoneit.shared.generated.resources.projects_empty_search_description
import justdoneit.shared.generated.resources.projects_empty_search_title
import justdoneit.shared.generated.resources.projects_filter_active
import justdoneit.shared.generated.resources.projects_filter_closed
import justdoneit.shared.generated.resources.projects_filter_completed
import justdoneit.shared.generated.resources.projects_filter_pool
import justdoneit.shared.generated.resources.projects_search_default_placeholder
import justdoneit.shared.generated.resources.projects_search_pool_placeholder
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.InfiniteScrollEffect
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.components.SearchBarField
import pl.kamilbaziak.justdoneit.ui.components.rememberScrolledPastTop
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsListScreen(
    uiState: ProjectsListUiState,
    showViewFilters: Boolean,
    isPoolMode: Boolean,
    onViewSelected: (ProjectView) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onProjectClick: (ProjectSummary) -> Unit,
    onClaimProject: (ProjectSummary) -> Unit,
    onNavigateToPool: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeLabel = stringResource(Res.string.projects_filter_active)
    val poolLabel = stringResource(Res.string.projects_filter_pool)
    val completedLabel = stringResource(Res.string.projects_filter_completed)
    val closedLabel = stringResource(Res.string.projects_filter_closed)
    val projectViewFilterOptions = remember(activeLabel, poolLabel, completedLabel, closedLabel) {
        listOf(
            FilterChipOption(ProjectView.ACTIVE, activeLabel, UiTestTags.PROJECTS_FILTER_ACTIVE),
            FilterChipOption(ProjectView.POOL, poolLabel, UiTestTags.PROJECTS_FILTER_POOL),
            FilterChipOption(ProjectView.COMPLETED, completedLabel, UiTestTags.PROJECTS_FILTER_COMPLETED),
            FilterChipOption(ProjectView.CLOSED, closedLabel, UiTestTags.PROJECTS_FILTER_CLOSED)
        )
    }

    val listState = rememberLazyListState()
    val showTopDivider = rememberScrolledPastTop(listState)
    LaunchedEffect(uiState.selectedView) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }
    InfiniteScrollEffect(
        listState = listState,
        hasMore = uiState.hasMore,
        isLoading = uiState.isLoading,
        isLoadingMore = uiState.isLoadingMore,
        actionError = uiState.actionError,
        onLoadNextPage = onLoadNextPage
    )

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SearchBarField(
            query = uiState.searchQuery,
            onQueryChange = onSearchQueryChanged,
            onSearchSubmit = onSearchSubmit,
            placeholder = stringResource(
                if (isPoolMode) {
                    Res.string.projects_search_pool_placeholder
                } else {
                    Res.string.projects_search_default_placeholder
                }
            ),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )

        if (showViewFilters) {
            AdaptiveFilterChipRow(
                options = projectViewFilterOptions,
                selected = uiState.selectedView,
                onSelected = onViewSelected
            )
        }

        if (showTopDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        PullToRefreshBox(
            isRefreshing = uiState.isLoading && uiState.items.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                uiState.isLoading && uiState.items.isEmpty() -> {
                    CardListSkeleton()
                }

                uiState.error != null && uiState.items.isEmpty() -> {
                    ErrorStateCard(
                        message = uiState.error.toUiText().asString(),
                        onRetryClick = onRefresh
                    )
                }

                uiState.items.isEmpty() -> {
                    val hasSearch = uiState.searchQuery.isNotBlank()
                    val emptyInfo = when {
                        hasSearch -> Triple(
                            stringResource(Res.string.projects_empty_search_title),
                            stringResource(
                                Res.string.projects_empty_search_description,
                                uiState.searchQuery.trim()
                            ),
                            null
                        )
                        isPoolMode || uiState.selectedView == ProjectView.POOL -> Triple(
                            stringResource(Res.string.projects_empty_pool_title),
                            stringResource(Res.string.projects_empty_pool_description),
                            null
                        )
                        uiState.selectedView == ProjectView.ACTIVE -> Triple(
                            stringResource(Res.string.projects_empty_active_title),
                            stringResource(Res.string.projects_empty_active_description),
                            stringResource(Res.string.projects_empty_go_to_pool)
                        )
                        uiState.selectedView == ProjectView.COMPLETED -> Triple(
                            stringResource(Res.string.projects_empty_completed_title),
                            stringResource(Res.string.projects_empty_completed_description),
                            null
                        )
                        else -> Triple(
                            stringResource(Res.string.projects_empty_closed_title),
                            stringResource(Res.string.projects_empty_closed_description),
                            null
                        )
                    }
                    EmptyStateCard(
                        icon = if (isPoolMode || uiState.selectedView == ProjectView.POOL) {
                            Icons.Rounded.Workspaces
                        } else {
                            Icons.AutoMirrored.Rounded.Assignment
                        },
                        title = emptyInfo.first,
                        description = emptyInfo.second,
                        actionLabel = emptyInfo.third,
                        onActionClick = if (emptyInfo.third != null) onNavigateToPool else null
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.items,
                            key = { it.id }
                        ) { project ->
                            val canShowClaim = (isPoolMode || uiState.selectedView == ProjectView.POOL) &&
                                project.activeAssignmentsCount == 0 &&
                                (project.status == ProjectStatus.PLANNED || project.status == ProjectStatus.IN_PROGRESS)
                            ProjectCard(
                                project = project,
                                showClaimAction = canShowClaim,
                                isClaiming = uiState.claimingProjectId == project.id,
                                onCardClick = { onProjectClick(project) },
                                onClaimClick = { onClaimProject(project) }
                            )
                        }

                        if (uiState.hasMore) {
                            item(key = "load-more") {
                                LoadMoreFooterButton(
                                    isLoadingMore = uiState.isLoadingMore,
                                    onClick = onLoadNextPage
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val previewProjectSummary = ProjectSummary(
    id = "project-1",
    title = "Remont łazienki ul. Leśna 14",
    address = "ul. Leśna 14/8, Warszawa",
    status = ProjectStatus.IN_PROGRESS,
    supervisorId = "user-sup",
    supervisorFullName = "Marek Kowalski",
    mainStageId = "stage-1",
    startDate = "2026-12-01",
    plannedEndDate = "2027-01-20",
    activeAssignmentsCount = 2,
    openMaterialRequestsCount = 1,
    createdAt = "2026-12-01T08:00:00Z",
    updatedAt = "2026-12-28T10:15:00Z"
)

@PreviewLightDark
@Composable
private fun ProjectsListScreenPreview() {
    JustDoneItTheme {
        Surface {
            ProjectsListScreen(
                uiState = ProjectsListUiState(items = listOf(previewProjectSummary)),
                showViewFilters = true,
                isPoolMode = false,
                onViewSelected = {},
                onSearchQueryChanged = {},
                onSearchSubmit = {},
                onRefresh = {},
                onLoadNextPage = {},
                onProjectClick = {},
                onClaimProject = {}
            )
        }
    }
}
