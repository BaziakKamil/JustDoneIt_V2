/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projects

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.common.resolveString
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectsListViewModel

@Composable
fun ProjectsRoute(
    shellViewModelStoreOwner: ViewModelStoreOwner,
    isManager: Boolean,
    snackbarHostState: SnackbarHostState,
    createProjectTrigger: SharedFlow<Unit>,
    onOpenProject: (String) -> Unit,
    onNavigateToPool: () -> Unit,
    viewModel: ProjectsListViewModel = koinViewModel(viewModelStoreOwner = shellViewModelStoreOwner)
) {
    val projectsState by viewModel.uiState.collectAsStateWithLifecycle()
    val createFormState by viewModel.createFormState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel, createProjectTrigger, isManager) {
        launch {
            viewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message.resolveString(), event.tone)
            }
        }
        if (isManager) {
            launch {
                createProjectTrigger.collect {
                    viewModel.openCreateSheet()
                }
            }
        }
    }

    ProjectsListScreen(
        uiState = projectsState,
        showViewFilters = true,
        isPoolMode = false,
        onViewSelected = viewModel::selectView,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSearchSubmit = viewModel::submitSearch,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onProjectClick = { project -> onOpenProject(project.id) },
        onClaimProject = viewModel::claimProject,
        onNavigateToPool = onNavigateToPool
    )

    if (isManager) {
        CreateProjectSheet(
            state = createFormState,
            onDismiss = viewModel::dismissCreateSheet,
            onTitleChanged = viewModel::onCreateTitleChanged,
            onAddressChanged = viewModel::onCreateAddressChanged,
            onDescriptionChanged = viewModel::onCreateDescriptionChanged,
            onSupervisorSelected = viewModel::onCreateSupervisorSelected,
            onStartDateChanged = viewModel::onCreateStartDateChanged,
            onPlannedEndDateChanged = viewModel::onCreatePlannedEndDateChanged,
            onMainStageTitleChanged = viewModel::onCreateMainStageTitleChanged,
            onToolsInputChanged = viewModel::onCreateToolsInputChanged,
            onSubmit = viewModel::submitCreateProject
        )
    }
}
