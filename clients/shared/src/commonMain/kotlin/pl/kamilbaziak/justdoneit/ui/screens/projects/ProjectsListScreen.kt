package pl.kamilbaziak.justdoneit.ui.screens.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.LoadMoreFooterButton
import pl.kamilbaziak.justdoneit.ui.components.SearchBarField
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveFilterChipRow
import pl.kamilbaziak.justdoneit.ui.platform.FilterChipOption

private val projectViewFilterOptions = listOf(
    FilterChipOption(ProjectView.ACTIVE, "Aktywne"),
    FilterChipOption(ProjectView.POOL, "Wolna pula"),
    FilterChipOption(ProjectView.COMPLETED, "Do odbioru"),
    FilterChipOption(ProjectView.CLOSED, "Zamknięte")
)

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
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SearchBarField(
            query = uiState.searchQuery,
            onQueryChange = onSearchQueryChanged,
            onSearchSubmit = onSearchSubmit,
            placeholder = if (isPoolMode) {
                "Szukaj w wolnej puli..."
            } else {
                "Szukaj po nazwie lub adresie..."
            },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )

        if (showViewFilters) {
            AdaptiveFilterChipRow(
                options = projectViewFilterOptions,
                selected = uiState.selectedView,
                onSelected = onViewSelected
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
                    val hasSearch = uiState.searchQuery.isNotBlank()
                    val emptyInfo = when {
                        hasSearch -> Triple(
                            "Brak wyników",
                            "Żaden projekt nie pasuje do frazy „${uiState.searchQuery.trim()}”.",
                            null
                        )
                        isPoolMode || uiState.selectedView == ProjectView.POOL -> Triple(
                            "Wolna pula jest pusta",
                            "Wszystkie aktualne projekty mają już przypisaną ekipę.",
                            null
                        )
                        uiState.selectedView == ProjectView.ACTIVE -> Triple(
                            "Brak aktywnych projektów",
                            "Nie masz obecnie przypisanych realizacji w toku. Sprawdź wolną pulę.",
                            "Przejdź do Wolnej puli"
                        )
                        uiState.selectedView == ProjectView.COMPLETED -> Triple(
                            "Brak projektów do odbioru",
                            "Ukończone realizacje czekające na odbiór pojawią się tutaj.",
                            null
                        )
                        else -> Triple(
                            "Brak zamkniętych projektów",
                            "Zarchiwizowane realizacje będą widoczne w tym widoku.",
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
