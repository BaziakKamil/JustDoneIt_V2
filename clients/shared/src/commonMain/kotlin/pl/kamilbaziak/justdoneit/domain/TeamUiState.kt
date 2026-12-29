/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError

data class TeamUiState(
    val roleFilter: UserRole? = null,
    val activeFilter: Boolean? = null,
    val searchQuery: String = "",
    val items: List<UserProfile> = emptyList(),
    val page: Int = 0,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isMutating: Boolean = false,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val permissions: RolePermissions = RolePermissions(),
    val currentUserId: String? = null
) {
    val hasMore: Boolean
        get() = page + 1 < totalPages
}
