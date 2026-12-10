package pl.justdoneit.shared

import java.time.Instant
import java.util.UUID

interface UserSessionInvalidator {
    fun invalidateUserSessions(userId: UUID, now: Instant? = null)
    fun evictAuthStateCache(userId: UUID)
}
