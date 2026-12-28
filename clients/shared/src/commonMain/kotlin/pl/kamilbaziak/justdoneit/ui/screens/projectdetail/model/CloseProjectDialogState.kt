package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.ui.common.UiText

data class CloseProjectDialogState(
    val isVisible: Boolean = false,
    val closureReason: String = "",
    val validationError: UiText? = null,
    val submitError: UiText? = null,
    val isSubmitting: Boolean = false
)
