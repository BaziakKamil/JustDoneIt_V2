/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class AssignWorkersSheetState(
    val isVisible: Boolean = false,
    val isLoadingMembers: Boolean = false,
    val availableMembers: List<UserProfile> = emptyList(),
    val selectedUserIds: Set<String> = emptySet(),
    val validationError: UiText? = null,
    val submitError: UiText? = null,
    val isSubmitting: Boolean = false
)
