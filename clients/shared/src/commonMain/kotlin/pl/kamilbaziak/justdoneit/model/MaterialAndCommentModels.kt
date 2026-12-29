/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class CreateMaterialRequest(
    val itemName: String,
    val quantityNote: String? = null,
    val stageId: String? = null
)

@Serializable
data class UpdateMaterialRequestStatusRequest(
    val status: MaterialRequestStatus
)

@Serializable
data class MaterialRequest(
    val id: String,
    val projectId: String,
    val stageId: String? = null,
    val requestedById: String,
    val requestedByFullName: String? = null,
    val targetSupervisorId: String,
    val targetSupervisorFullName: String? = null,
    val itemName: String,
    val quantityNote: String? = null,
    val status: MaterialRequestStatus,
    val createdAt: String,
    val resolvedAt: String? = null,
    val resolvedById: String? = null,
    val resolvedByFullName: String? = null
)

@Serializable
data class CreateProjectCommentRequest(
    val content: String
)

@Serializable
data class ProjectComment(
    val id: String,
    val projectId: String,
    val authorId: String,
    val authorFullName: String? = null,
    val content: String,
    val createdAt: String
)
