package pl.justdoneit.shared

import java.time.Instant
import java.util.UUID

interface UserSessionInvalidator {
    fun invalidateUserSessions(userId: UUID, now: Instant? = null)
    fun invalidateCompanySessions(companyId: UUID, now: Instant? = null)
    fun revokePasswordResetTokens(userId: UUID, now: Instant? = null)
    fun evictAuthStateCache(userId: UUID)
    fun evictCompanyAuthStateCache(companyId: UUID)
}
