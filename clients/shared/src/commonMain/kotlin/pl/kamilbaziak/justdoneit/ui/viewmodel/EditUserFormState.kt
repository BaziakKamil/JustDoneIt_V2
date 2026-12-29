/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class EditUserFormState(
    val isVisible: Boolean = false,
    val userId: String = "",
    val username: String = "",
    val isSelf: Boolean = false,
    val fullName: String = "",
    val specialization: String = "",
    val role: UserRole = UserRole.WORKER,
    val email: String = "",
    val phone: String = "",
    val originalEmail: String? = null,
    val originalPhone: String? = null,
    val isActive: Boolean = true,
    val isSubmitting: Boolean = false,
    val validationError: UiText? = null,
    val submitError: UiText? = null
) {
    override fun toString(): String =
        "EditUserFormState(isVisible=$isVisible, userId=$userId, username=***, isSelf=$isSelf, fullName=***, specialization=$specialization, role=$role, email=***, phone=***, isActive=$isActive, isSubmitting=$isSubmitting, hasValidationError=${validationError != null}, hasSubmitError=${submitError != null})"
}
