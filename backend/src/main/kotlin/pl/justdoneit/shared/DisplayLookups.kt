package pl.justdoneit.shared

import java.util.UUID

/**
 * Minimal non-sensitive user display projection for enriching domain DTOs (project cards,
 * stage assignments, material requests, comments, attachments) without exposing contact PII
 * or requiring `WORKER` clients to query `/api/v1/users`.
 */
data class UserDisplayInfo(
    val id: UUID,
    val fullName: String,
    val specialization: String
)

interface UserDisplayLookup {
    fun findByIds(userIds: Collection<UUID>): Map<UUID, UserDisplayInfo>
}

interface ProjectOpenMaterialRequestCounter {
    fun countOpenByProjectIds(projectIds: Collection<UUID>): Map<UUID, Int>
}
