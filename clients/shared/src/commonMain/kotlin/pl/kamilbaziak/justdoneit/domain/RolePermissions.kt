/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole

/**
 * Global role-based UI capabilities independent of a specific project.
 */
data class RolePermissions(
    val canCreateProject: Boolean = false,
    val canViewTeam: Boolean = false,
    val canManageTeam: Boolean = false
) {
    companion object {
        fun evaluate(user: UserProfile?): RolePermissions {
            if (user == null || !user.isActive || user.mustChangePassword) return RolePermissions()
            return RolePermissions(
                canCreateProject = user.role == UserRole.ADMIN || user.role == UserRole.SUPERVISOR,
                canViewTeam = user.role == UserRole.ADMIN || user.role == UserRole.SUPERVISOR,
                canManageTeam = user.role == UserRole.ADMIN
            )
        }
    }
}
