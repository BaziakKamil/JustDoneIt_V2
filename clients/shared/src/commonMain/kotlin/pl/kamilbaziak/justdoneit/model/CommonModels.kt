/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    SUPER_ADMIN,
    ADMIN,
    SUPERVISOR,
    WORKER;

    companion object {
        val COMPANY_ROLES: List<UserRole> = listOf(ADMIN, SUPERVISOR, WORKER)
    }
}

@Serializable
enum class ProjectStatus {
    PLANNED,
    IN_PROGRESS,
    DELAYED,
    COMPLETED,
    CLOSED
}

@Serializable
enum class ProjectView {
    ALL,
    ACTIVE,
    POOL,
    COMPLETED,
    CLOSED
}

@Serializable
enum class StageStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED
}

@Serializable
enum class AssignmentSource {
    ASSIGNED,
    SELF_CLAIMED
}

@Serializable
enum class MaterialRequestStatus {
    OPEN,
    PREPARED,
    RESOLVED
}

@Serializable
enum class AttachmentType {
    PLAN_PDF,
    SITE_PHOTO,
    STAGE_PHOTO,
    OTHER
}

@Serializable
enum class NotificationType {
    MATERIAL_REQUEST_CREATED,
    MATERIAL_REQUEST_STATUS_CHANGED,
    STAGE_ASSIGNED,
    PROJECT_CLOSED,
    SUPERVISOR_CHANGED
}

@Serializable
data class PageResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)
