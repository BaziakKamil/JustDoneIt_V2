/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.pool

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.ui.common.resolveString
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.screens.projects.ProjectsListScreen
import pl.kamilbaziak.justdoneit.ui.viewmodel.PoolViewModel

@Composable
fun PoolRoute(
    shellViewModelStoreOwner: ViewModelStoreOwner,
    snackbarHostState: SnackbarHostState,
    onOpenProject: (String) -> Unit,
    viewModel: PoolViewModel = koinViewModel(viewModelStoreOwner = shellViewModelStoreOwner)
) {
    val poolState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.showJustDoneItSnackbar(event.message.resolveString(), event.tone)
        }
    }

    ProjectsListScreen(
        uiState = poolState,
        showViewFilters = false,
        isPoolMode = true,
        onViewSelected = {},
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSearchSubmit = viewModel::submitSearch,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onProjectClick = { project -> onOpenProject(project.id) },
        onClaimProject = viewModel::claimProject
    )
}
