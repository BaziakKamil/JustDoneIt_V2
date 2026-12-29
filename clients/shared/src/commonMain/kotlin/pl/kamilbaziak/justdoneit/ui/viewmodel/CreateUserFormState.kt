/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.UiText

data class CreateUserFormState(
    val isVisible: Boolean = false,
    val username: String = "",
    val fullName: String = "",
    val specialization: String = "",
    val role: UserRole = UserRole.WORKER,
    val email: String = "",
    val phone: String = "",
    val isSubmitting: Boolean = false,
    val validationError: UiText? = null,
    val submitError: UiText? = null
) {
    override fun toString(): String =
        "CreateUserFormState(isVisible=$isVisible, username=***, fullName=***, specialization=$specialization, role=$role, email=***, phone=***, isSubmitting=$isSubmitting, hasValidationError=${validationError != null}, hasSubmitError=${submitError != null})"
}
