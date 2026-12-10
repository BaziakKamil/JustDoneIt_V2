package pl.justdoneit.project

enum class ProjectStatus {
    PLANNED,
    IN_PROGRESS,
    DELAYED,
    COMPLETED,
    CLOSED
}

enum class ProjectView {
    ALL,
    ACTIVE,
    POOL,
    COMPLETED,
    CLOSED
}

object ProjectErrorCodes {
    const val PROJECT_CLOSED = "PROJECT_CLOSED"
    const val SUPERVISOR_CHANGE_FORBIDDEN = "SUPERVISOR_CHANGE_FORBIDDEN"
    const val STAGE_NOT_FOUND = "STAGE_NOT_FOUND"
}
