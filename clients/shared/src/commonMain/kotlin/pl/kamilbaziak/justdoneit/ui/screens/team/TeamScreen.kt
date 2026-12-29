/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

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
import androidx.compose.material.icons.rounded.Group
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
import justdoneit.shared.generated.resources.team_empty_description
import justdoneit.shared.generated.resources.team_empty_filtered_description
import justdoneit.shared.generated.resources.team_empty_title
import justdoneit.shared.generated.resources.team_filter_role_all
import justdoneit.shared.generated.resources.team_filter_status_active
import justdoneit.shared.generated.resources.team_filter_status_all
import justdoneit.shared.generated.resources.team_filter_status_inactive
import justdoneit.shared.generated.resources.team_search_placeholder
import justdoneit.shared.generated.resources.team_supervisor_readonly_banner
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.RolePermissions
import pl.kamilbaziak.justdoneit.domain.TeamUiState
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.labelResource
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.InfiniteScrollEffect
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.components.SearchBarField
import pl.kamilbaziak.justdoneit.ui.components.rememberScrolledPastTop
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamScreen(
    uiState: TeamUiState,
    onSearchQueryChanged: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onRoleFilterSelected: (UserRole?) -> Unit,
    onActiveFilterSelected: (Boolean?) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onEditUserClick: (UserProfile) -> Unit,
    onResetPasswordClick: (UserProfile) -> Unit,
    onToggleActiveClick: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val canManage = uiState.permissions.canManageTeam
    val allRolesLabel = stringResource(Res.string.team_filter_role_all)
    val adminLabel = stringResource(UserRole.ADMIN.labelResource())
    val supervisorLabel = stringResource(UserRole.SUPERVISOR.labelResource())
    val workerLabel = stringResource(UserRole.WORKER.labelResource())
    val roleFilterOptions = remember(allRolesLabel, adminLabel, supervisorLabel, workerLabel) {
        listOf(
            FilterChipOption<UserRole?>(null, allRolesLabel),
            FilterChipOption<UserRole?>(UserRole.ADMIN, adminLabel),
            FilterChipOption<UserRole?>(UserRole.SUPERVISOR, supervisorLabel),
            FilterChipOption<UserRole?>(UserRole.WORKER, workerLabel)
        )
    }
    val allStatusesLabel = stringResource(Res.string.team_filter_status_all)
    val activeLabel = stringResource(Res.string.team_filter_status_active)
    val inactiveLabel = stringResource(Res.string.team_filter_status_inactive)
    val activeFilterOptions = remember(allStatusesLabel, activeLabel, inactiveLabel) {
        listOf(
            FilterChipOption<Boolean?>(null, allStatusesLabel),
            FilterChipOption<Boolean?>(true, activeLabel),
            FilterChipOption<Boolean?>(false, inactiveLabel)
        )
    }

    val listState = rememberLazyListState()
    val showTopDivider = rememberScrolledPastTop(listState)
    LaunchedEffect(uiState.roleFilter, uiState.activeFilter) {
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
        if (!canManage) {
            InlineInfoBanner(
                message = stringResource(Res.string.team_supervisor_readonly_banner),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
        }

        SearchBarField(
            query = uiState.searchQuery,
            onQueryChange = onSearchQueryChanged,
            onSearchSubmit = onSearchSubmit,
            placeholder = stringResource(Res.string.team_search_placeholder),
            modifier = Modifier.padding(
                start = 16.dp,
                end = 16.dp,
                top = if (canManage) 8.dp else 0.dp
            )
        )

        AdaptiveFilterChipRow(
            options = roleFilterOptions,
            selected = uiState.roleFilter,
            onSelected = onRoleFilterSelected
        )

        if (canManage) {
            AdaptiveFilterChipRow(
                options = activeFilterOptions,
                selected = uiState.activeFilter,
                onSelected = onActiveFilterSelected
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
                    EmptyStateCard(
                        icon = Icons.Rounded.Group,
                        title = stringResource(Res.string.team_empty_title),
                        description = stringResource(
                            if (uiState.searchQuery.isNotBlank()) {
                                Res.string.team_empty_filtered_description
                            } else {
                                Res.string.team_empty_description
                            }
                        )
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
                        ) { member ->
                            val isSelf = member.id == uiState.currentUserId
                            TeamMemberCard(
                                user = member,
                                isSelf = isSelf,
                                canManage = canManage,
                                isMutating = uiState.isMutating,
                                onEditClick = { onEditUserClick(member) },
                                onResetPasswordClick = { onResetPasswordClick(member) },
                                onToggleActiveClick = { onToggleActiveClick(member) }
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

@PreviewLightDark
@Composable
private fun TeamScreenPreview() {
    JustDoneItTheme {
        Surface {
            TeamScreen(
                uiState = TeamUiState(
                    items = listOf(previewTeamMember),
                    permissions = RolePermissions(canViewTeam = true, canManageTeam = true)
                ),
                onSearchQueryChanged = {},
                onSearchSubmit = {},
                onRoleFilterSelected = {},
                onActiveFilterSelected = {},
                onRefresh = {},
                onLoadNextPage = {},
                onEditUserClick = {},
                onResetPasswordClick = {},
                onToggleActiveClick = {}
            )
        }
    }
}
