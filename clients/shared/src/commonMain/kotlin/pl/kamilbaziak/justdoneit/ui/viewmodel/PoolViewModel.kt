/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

class PoolViewModel(
    private val stateHolder: ProjectsListStateHolder
) : ViewModel() {
    val uiState: StateFlow<ProjectsListUiState> = stateHolder.state

    private val _snackbarEvents = MutableSharedFlow<UiSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<UiSnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val _projectClaimedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val projectClaimedEvents: SharedFlow<Unit> = _projectClaimedEvents.asSharedFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            stateHolder.selectView(ProjectView.POOL)
        }
    }

    fun onSearchQueryChanged(query: String) {
        stateHolder.updateSearchQuery(query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            stateHolder.refresh()
        }
    }

    fun submitSearch() {
        searchJob?.cancel()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            stateHolder.refresh()
        }
    }

    fun loadNextPage() {
        viewModelScope.launch {
            val result = stateHolder.loadNextPage()
            if (result is ApiResult.Failure) {
                _snackbarEvents.tryEmit(
                    UiSnackbarEvent(result.error.toUiText(), SnackbarTone.ERROR)
                )
            }
        }
    }

    fun claimProject(project: ProjectSummary) {
        viewModelScope.launch {
            claimProjectFromPoolAndEmit(
                stateHolder = stateHolder,
                project = project,
                snackbarEvents = _snackbarEvents,
                projectClaimedEvents = _projectClaimedEvents
            )
        }
    }
}
