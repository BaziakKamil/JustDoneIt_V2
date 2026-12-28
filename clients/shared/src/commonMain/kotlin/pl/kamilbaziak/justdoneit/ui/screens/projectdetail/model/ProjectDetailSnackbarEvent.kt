package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

data class ProjectDetailSnackbarEvent(
    val message: UiText,
    val tone: SnackbarTone
)
