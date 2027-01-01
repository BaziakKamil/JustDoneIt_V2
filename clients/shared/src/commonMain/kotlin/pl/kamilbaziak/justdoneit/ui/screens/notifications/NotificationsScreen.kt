/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.notifications_empty_all_description
import justdoneit.shared.generated.resources.notifications_empty_all_title
import justdoneit.shared.generated.resources.notifications_empty_unread_description
import justdoneit.shared.generated.resources.notifications_empty_unread_title
import justdoneit.shared.generated.resources.notifications_filter_all
import justdoneit.shared.generated.resources.notifications_filter_unread
import justdoneit.shared.generated.resources.notifications_mark_all_read
import justdoneit.shared.generated.resources.notifications_unread_count
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.NotificationsUiState
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.InfiniteScrollEffect
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.components.rememberScrolledPastTop
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    onUnreadOnlyChanged: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onMarkAllAsRead: () -> Unit,
    onNotificationClick: (NotificationItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val allLabel = stringResource(Res.string.notifications_filter_all)
    val unreadLabel = stringResource(Res.string.notifications_filter_unread)
    val notificationFilterOptions = remember(allLabel, unreadLabel) {
        listOf(
            FilterChipOption(false, allLabel),
            FilterChipOption(true, unreadLabel)
        )
    }

    val listState = rememberLazyListState()
    val showTopDivider = rememberScrolledPastTop(listState)
    LaunchedEffect(uiState.unreadOnly) {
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
        AdaptiveFilterChipRow(
            options = notificationFilterOptions,
            selected = uiState.unreadOnly,
            onSelected = onUnreadOnlyChanged,
            modifier = Modifier.padding(top = 8.dp)
        )

        if (uiState.unreadCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.notifications_unread_count, uiState.unreadCount),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.onSurfaceVariant
                )
                TextButton(
                    onClick = onMarkAllAsRead,
                    enabled = !uiState.isMutating,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(UiTestTags.NOTIFICATIONS_MARK_ALL_READ_BUTTON)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.notifications_mark_all_read),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }

        if (showTopDivider) {
            HorizontalDivider(color = colors.outlineVariant)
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
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(
                            if (uiState.unreadOnly) {
                                Res.string.notifications_empty_unread_title
                            } else {
                                Res.string.notifications_empty_all_title
                            }
                        ),
                        description = stringResource(
                            if (uiState.unreadOnly) {
                                Res.string.notifications_empty_unread_description
                            } else {
                                Res.string.notifications_empty_all_description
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
                        ) { item ->
                            NotificationCard(
                                item = item,
                                onClick = { onNotificationClick(item) }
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
private fun NotificationsScreenPreview() {
    JustDoneItTheme {
        Surface {
            NotificationsScreen(
                uiState = NotificationsUiState(
                    items = listOf(previewNotificationItem),
                    unreadCount = 1L
                ),
                onUnreadOnlyChanged = {},
                onRefresh = {},
                onLoadNextPage = {},
                onMarkAllAsRead = {},
                onNotificationClick = {}
            )
        }
    }
}
