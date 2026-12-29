/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class CreateProjectFormState(
    val isVisible: Boolean = false,
    val title: String = "",
    val address: String = "",
    val description: String = "",
    val selectedSupervisorId: String = "",
    val isSupervisorLocked: Boolean = false,
    val eligibleSupervisors: List<UserProfile> = emptyList(),
    val isLoadingSupervisors: Boolean = false,
    val startDate: String = "",
    val plannedEndDate: String = "",
    val mainStageTitle: String = "",
    val toolsInput: String = "",
    val isSubmitting: Boolean = false,
    val validationError: UiText? = null,
    val submitError: UiText? = null
) {
    override fun toString(): String =
        "CreateProjectFormState(isVisible=$isVisible, title=***, address=***, description=***, " +
            "selectedSupervisorId=$selectedSupervisorId, isSupervisorLocked=$isSupervisorLocked, " +
            "supervisorsCount=${eligibleSupervisors.size}, isLoadingSupervisors=$isLoadingSupervisors, " +
            "startDate=$startDate, plannedEndDate=$plannedEndDate, isSubmitting=$isSubmitting, " +
            "hasValidationError=${validationError != null}, hasSubmitError=${submitError != null})"
}
