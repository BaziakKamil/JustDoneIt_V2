/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.network.ApiError

data class ProjectsListUiState(
    val selectedView: ProjectView = ProjectView.ACTIVE,
    val assignedToMeOnly: Boolean = false,
    val supervisorId: String? = null,
    val searchQuery: String = "",
    val sort: String? = null,
    val items: List<ProjectSummary> = emptyList(),
    val page: Int = 0,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isCreatingProject: Boolean = false,
    val claimingProjectId: String? = null,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val permissions: RolePermissions = RolePermissions()
) {
    val hasMore: Boolean
        get() = page + 1 < totalPages
}
