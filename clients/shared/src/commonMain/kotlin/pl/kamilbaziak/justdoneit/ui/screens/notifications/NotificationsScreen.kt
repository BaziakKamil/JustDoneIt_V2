package pl.kamilbaziak.justdoneit.ui.screens.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.domain.NotificationsUiState
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationType
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

private val notificationFilterOptions = listOf(
    FilterChipOption(false, "Wszystkie"),
    FilterChipOption(true, "Nieprzeczytane")
)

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
                    text = "Nieprzeczytane: ${uiState.unreadCount}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.onSurfaceVariant
                )
                TextButton(
                    onClick = onMarkAllAsRead,
                    enabled = !uiState.isMutating,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Oznacz wszystkie",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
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
                    CardListSkeleton(itemCount = 4)
                }

                uiState.error != null && uiState.items.isEmpty() -> {
                    ErrorStateCard(
                        message = uiState.error.toPolishMessage(),
                        onRetryClick = onRefresh
                    )
                }

                uiState.items.isEmpty() -> {
                    EmptyStateCard(
                        icon = Icons.Rounded.Notifications,
                        title = if (uiState.unreadOnly) {
                            "Wszystko przeczytane"
                        } else {
                            "Brak powiadomień"
                        },
                        description = if (uiState.unreadOnly) {
                            "Nie masz nieprzeczytanych alertów."
                        } else {
                            "Powiadomienia o brakach materiałowych, przypisaniach i zamknięciach pojawią się tutaj."
                        }
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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

@Composable
private fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val extended = JustDoneItTheme.extendedColors
    val (icon, iconTint) = when (item.type) {
        NotificationType.MATERIAL_REQUEST_CREATED ->
            Icons.Rounded.Inventory2 to extended.materialOpen.content
        NotificationType.MATERIAL_REQUEST_STATUS_CHANGED ->
            Icons.Rounded.Inventory2 to extended.materialPrepared.content
        NotificationType.STAGE_ASSIGNED ->
            Icons.Rounded.GroupAdd to extended.statusInProgress.content
        NotificationType.SUPERVISOR_CHANGED ->
            Icons.Rounded.SupervisorAccount to extended.statusPlanned.content
        NotificationType.PROJECT_CLOSED ->
            Icons.Rounded.Lock to extended.statusClosed.content
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (item.isRead) colors.surface else colors.primaryContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isRead) colors.outlineVariant else colors.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.SemiBold
                        ),
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(extended.accentMuted)
                        )
                    }
                }
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = formatIsoTimestampToPolish(item.createdAt),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
