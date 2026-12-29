/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class EditProjectSheetState(
    val isVisible: Boolean = false,
    val title: String = "",
    val address: String = "",
    val description: String = "",
    val selectedSupervisorId: String = "",
    val canChangeSupervisor: Boolean = false,
    val eligibleSupervisors: List<UserProfile> = emptyList(),
    val isLoadingSupervisors: Boolean = false,
    val startDate: String = "",
    val plannedEndDate: String = "",
    val validationError: UiText? = null,
    val submitError: UiText? = null,
    val isSubmitting: Boolean = false
)
