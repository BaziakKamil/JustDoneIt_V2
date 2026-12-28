package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.ui.common.UiText

data class StatusReasonSheetState(
    val isVisible: Boolean = false,
    val action: ProjectStatusAction = ProjectStatusAction.MARK_DELAYED,
    val reason: String = "",
    val validationError: UiText? = null,
    val submitError: UiText? = null,
    val isSubmitting: Boolean = false
)
