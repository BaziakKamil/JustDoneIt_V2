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
    const val PROJECT_NOT_IN_POOL = "PROJECT_NOT_IN_POOL"
    const val SUPERVISOR_CHANGE_FORBIDDEN = "SUPERVISOR_CHANGE_FORBIDDEN"
    const val STAGE_NOT_FOUND = "STAGE_NOT_FOUND"
    const val STAGE_ALREADY_CLAIMED = "STAGE_ALREADY_CLAIMED"
    const val STAGE_ALREADY_COMPLETED = "STAGE_ALREADY_COMPLETED"
    const val ASSIGNMENT_NOT_FOUND = "ASSIGNMENT_NOT_FOUND"
}
