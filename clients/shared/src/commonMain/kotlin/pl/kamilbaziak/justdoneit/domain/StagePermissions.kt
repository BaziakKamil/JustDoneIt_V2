/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.UserProfile

/**
 * Stage-level UI capabilities derived from [UserProfile], parent [ProjectDetails], and [StageDetails].
 * Always strictly read-only when the parent project is [ProjectStatus.CLOSED].
 */
data class StagePermissions(
    val isInPool: Boolean = false,
    val isAssignedToCurrentUser: Boolean = false,
    val canEditStage: Boolean = false,
    val canManageAssignments: Boolean = false,
    val canClaim: Boolean = false,
    val canStart: Boolean = false,
    val canComplete: Boolean = false
)
