package pl.kamilbaziak.justdoneit.ui.viewmodel

import kotlinx.coroutines.flow.MutableSharedFlow
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

internal const val SEARCH_DEBOUNCE_MS = 300L

data class UiSnackbarEvent(
    val message: String,
    val tone: SnackbarTone = SnackbarTone.INFO
)

internal suspend fun claimProjectFromPoolAndEmit(
    stateHolder: ProjectsListStateHolder,
    project: ProjectSummary,
    snackbarEvents: MutableSharedFlow<UiSnackbarEvent>,
    projectClaimedEvents: MutableSharedFlow<Unit>
) {
    val stageId = project.mainStageId ?: return
    when (val result = stateHolder.claimProjectFromPool(project.id, stageId)) {
        is ApiResult.Success -> {
            snackbarEvents.tryEmit(
                UiSnackbarEvent(
                    message = "Projekt „${project.title}” został pobrany z wolnej puli.",
                    tone = SnackbarTone.SUCCESS
                )
            )
            projectClaimedEvents.tryEmit(Unit)
        }
        is ApiResult.Failure -> {
            snackbarEvents.tryEmit(
                UiSnackbarEvent(
                    message = result.error.toPolishMessage(),
                    tone = SnackbarTone.ERROR
                )
            )
            val isPoolRace = result.error is ApiError.Http &&
                (result.error.code == ApiErrorCodes.STAGE_ALREADY_CLAIMED ||
                    result.error.code == ApiErrorCodes.PROJECT_NOT_IN_POOL)
            if (isPoolRace) {
                projectClaimedEvents.tryEmit(Unit)
            }
        }
    }
}
