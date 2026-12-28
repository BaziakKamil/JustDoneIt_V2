package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.domain.TeamUiState
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.toPolishLabel
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.common.userInitials
import pl.kamilbaziak.justdoneit.ui.components.ActiveStatusPill
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.components.SearchBarField
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption
import pl.kamilbaziak.justdoneit.ui.theme.tabular

private val roleFilterOptions = listOf(
    FilterChipOption<UserRole?>(null, "Wszyscy"),
    FilterChipOption<UserRole?>(UserRole.ADMIN, UserRole.ADMIN.toPolishLabel()),
    FilterChipOption<UserRole?>(UserRole.SUPERVISOR, UserRole.SUPERVISOR.toPolishLabel()),
    FilterChipOption<UserRole?>(UserRole.WORKER, UserRole.WORKER.toPolishLabel())
)

private val activeFilterOptions = listOf(
    FilterChipOption<Boolean?>(null, "Wszystkie statusy"),
    FilterChipOption<Boolean?>(true, "Aktywni"),
    FilterChipOption<Boolean?>(false, "Nieaktywni")
)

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

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!canManage) {
            InlineInfoBanner(
                message = "Tryb podglądu: widzisz wyłącznie aktywnych członków zespołu.",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
        }

        SearchBarField(
            query = uiState.searchQuery,
            onQueryChange = onSearchQueryChanged,
            onSearchSubmit = onSearchSubmit,
            placeholder = "Szukaj po imieniu, loginie lub specjalizacji...",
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
                        icon = Icons.Rounded.Group,
                        title = "Brak użytkowników",
                        description = if (uiState.searchQuery.isNotBlank()) {
                            "Żadne konto nie pasuje do podanych filtrów."
                        } else {
                            "Lista zespołu jest obecnie pusta."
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamMemberCard(
    user: UserProfile,
    isSelf: Boolean,
    canManage: Boolean,
    isMutating: Boolean,
    onEditClick: () -> Unit,
    onResetPasswordClick: () -> Unit,
    onToggleActiveClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = userInitials(user.fullName),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onPrimaryContainer
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isSelf) "${user.fullName} (Ty)" else user.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RoleBadge(role = user.role)
                if (canManage) {
                    ActiveStatusPill(isActive = user.isActive)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (user.specialization.isNotBlank()) {
                    MemberInfoLine(
                        icon = Icons.Rounded.Build,
                        text = user.specialization,
                        tabular = false
                    )
                }
                user.email?.takeIf { it.isNotBlank() }?.let { email ->
                    MemberInfoLine(
                        icon = Icons.Rounded.AlternateEmail,
                        text = email,
                        tabular = false
                    )
                }
                user.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                    MemberInfoLine(
                        icon = Icons.Rounded.Phone,
                        text = phone,
                        tabular = true
                    )
                }
            }

            if (canManage) {
                HorizontalDivider(color = colors.outlineVariant)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = onEditClick,
                        enabled = !isMutating,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Edytuj",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    TextButton(
                        onClick = onResetPasswordClick,
                        enabled = !isMutating && user.isActive,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockReset,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Resetuj hasło",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    if (!isSelf) {
                        TextButton(
                            onClick = onToggleActiveClick,
                            enabled = !isMutating,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = if (user.isActive) {
                                    Icons.Rounded.PersonOff
                                } else {
                                    Icons.Rounded.PersonOutline
                                },
                                contentDescription = null,
                                tint = if (user.isActive) colors.error else colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (user.isActive) "Dezaktywuj" else "Aktywuj",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (user.isActive) colors.error else colors.primary,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberInfoLine(
    icon: ImageVector,
    text: String,
    tabular: Boolean
) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = if (tabular) {
                MaterialTheme.typography.bodyMedium.tabular()
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = colors.onSurfaceVariant
        )
    }
}
