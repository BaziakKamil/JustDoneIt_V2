package pl.justdoneit.auth

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import pl.justdoneit.user.toProfileResponse
import java.time.Clock
import java.time.Instant
import java.util.Locale
import java.util.UUID

@Service
class AuthService(
    private val companyRepository: CompanyRepository,
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val usernameNormalizer: UsernameNormalizer,
    private val companySlugNormalizer: CompanySlugNormalizer,
    private val jwtService: JwtService,
    private val refreshTokenGenerator: RefreshTokenGenerator,
    private val jwtProperties: JwtProperties,
    private val loginRateLimiter: LoginRateLimiter,
    private val userSessionInvalidator: UserSessionInvalidator,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    private val dummyPasswordHash: String =
        checkNotNull(passwordEncoder.encode("justdoneit-timing-equalizer-placeholder"))

    fun login(request: LoginRequest, clientIp: String): AuthTokenResponse {
        val rawCompanySlug = request.companySlug
        val isPlatformLogin = rawCompanySlug.isNullOrBlank()
        val normalizedSlug = if (isPlatformLogin) null else companySlugNormalizer.normalizeOrNull(rawCompanySlug)
        val tenantKey = when {
            isPlatformLogin -> LoginRateLimiter.PLATFORM_TENANT_KEY
            normalizedSlug != null -> normalizedSlug
            else -> LoginRateLimiter.INVALID_TENANT_KEY
        }

        val normalizedUsername = usernameNormalizer.normalizeOrNull(request.username)
        val isNormalizedUsername = normalizedUsername != null && (isPlatformLogin || normalizedSlug != null)
        val rateLimitUsernameKey = normalizedUsername ?: request.username.trim().lowercase(Locale.ROOT)
        loginRateLimiter.acquireLoginPermit(clientIp, rateLimitUsernameKey, isNormalizedUsername, tenantKey)

        var permitSettled = false
        try {
            val resolved = resolveLoginCandidate(isPlatformLogin, normalizedSlug, normalizedUsername)
            val user = resolved?.first
            val company = resolved?.second

            if (user == null || PasswordPolicy.exceedsBcryptByteLimit(request.password)) {
                passwordEncoder.matches("timing-equalizer", dummyPasswordHash)
                loginRateLimiter.recordLoginFailure(clientIp, rateLimitUsernameKey, isNormalizedUsername, tenantKey)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            if (!passwordEncoder.matches(request.password, user.passwordHash) || !user.isActive) {
                loginRateLimiter.recordLoginFailure(clientIp, rateLimitUsernameKey, isNormalizedUsername, tenantKey)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            val now = clock.instant()
            val txResult = transactionTemplate.execute {
                val lockedUser = userRepository.findByIdForUpdate(user.id)
                    ?: return@execute null
                if (!lockedUser.isActive || lockedUser.tokenVersion != user.tokenVersion) {
                    return@execute null
                }
                val lockedCompany = lockedUser.companyId?.let { companyId ->
                    companyRepository.findById(companyId).orElse(null)?.takeIf { it.isActive }
                        ?: return@execute null
                }
                Triple(
                    lockedUser,
                    lockedCompany ?: company,
                    issueRefreshToken(lockedUser.id, familyId = UUID.randomUUID(), now = now)
                )
            }
            if (txResult == null) {
                loginRateLimiter.recordLoginFailure(clientIp, rateLimitUsernameKey, isNormalizedUsername, tenantKey)
                permitSettled = true
                throw InvalidCredentialsException()
            }
            val (freshUser, freshCompany, rawRefreshToken) = txResult
            loginRateLimiter.recordLoginSuccess(clientIp, rateLimitUsernameKey, isNormalizedUsername, tenantKey)
            permitSettled = true
            val accessToken = jwtService.generateAccessToken(freshUser)

            return AuthTokenResponse(
                accessToken = accessToken,
                refreshToken = rawRefreshToken,
                expiresInSeconds = jwtService.accessTokenExpiresInSeconds(),
                user = freshUser.toProfileResponse(freshCompany)
            )
        } finally {
            if (!permitSettled) {
                loginRateLimiter.releaseLoginOnUnexpectedError(
                    clientIp,
                    rateLimitUsernameKey,
                    isNormalizedUsername,
                    tenantKey
                )
            }
        }
    }

    @Transactional(noRollbackFor = [InvalidTokenException::class])
    fun refresh(request: RefreshRequest, clientIp: String): TokenPairResponse {
        loginRateLimiter.checkAuthEndpointRateLimit(clientIp, "refresh")

        val tokenHash = refreshTokenGenerator.sha256Hex(request.refreshToken)
        // Scalar query avoids populating Hibernate L1 cache before acquiring users -> refresh_tokens locks
        val tokenOwnerId = refreshTokenRepository.findUserIdByTokenHash(tokenHash)
            ?: throw InvalidTokenException()

        val user = userRepository.findByIdForUpdate(tokenOwnerId)
        val storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
            ?: throw InvalidTokenException()

        val now = clock.instant()

        if (storedToken.revokedAt != null) {
            refreshTokenRepository.revokeAllByFamilyId(storedToken.familyId, now)
            throw InvalidTokenException()
        }

        if (!storedToken.expiresAt.isAfter(now)) {
            storedToken.revokedAt = now
            refreshTokenRepository.save(storedToken)
            throw InvalidTokenException()
        }

        if (user == null || !user.isActive || !isCompanyActive(user.companyId)) {
            userSessionInvalidator.invalidateUserSessions(storedToken.userId, now)
            throw InvalidTokenException()
        }

        storedToken.revokedAt = now
        refreshTokenRepository.save(storedToken)

        val newAccessToken = jwtService.generateAccessToken(user)
        val newRawRefreshToken = issueRefreshToken(user.id, familyId = storedToken.familyId, now = now)

        return TokenPairResponse(
            accessToken = newAccessToken,
            refreshToken = newRawRefreshToken,
            expiresInSeconds = jwtService.accessTokenExpiresInSeconds()
        )
    }

    @Transactional
    fun logout(request: LogoutRequest, clientIp: String) {
        loginRateLimiter.checkAuthEndpointRateLimit(clientIp, "logout")

        val tokenHash = refreshTokenGenerator.sha256Hex(request.refreshToken)
        val storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash) ?: return
        refreshTokenRepository.revokeAllByFamilyId(storedToken.familyId, clock.instant())
    }

    fun changePassword(userId: UUID, request: ChangePasswordRequest): TokenPairResponse {
        loginRateLimiter.acquireChangePasswordPermit(userId)
        var permitSettled = false
        try {
            val user = userRepository.findById(userId).orElseThrow { InvalidCredentialsException() }
            if (!user.isActive || !isCompanyActive(user.companyId)) {
                throw InvalidCredentialsException()
            }
            if (PasswordPolicy.exceedsBcryptByteLimit(request.currentPassword) ||
                !passwordEncoder.matches(request.currentPassword, user.passwordHash)
            ) {
                loginRateLimiter.recordChangePasswordFailure(userId)
                permitSettled = true
                throw InvalidCurrentPasswordException()
            }
            if (request.newPassword == request.currentPassword) {
                loginRateLimiter.recordChangePasswordSuccess(userId)
                permitSettled = true
                throw NewPasswordSameAsCurrentException()
            }

            val encodedNewPassword = checkNotNull(passwordEncoder.encode(request.newPassword))
            loginRateLimiter.recordChangePasswordSuccess(userId)
            permitSettled = true

            val now = clock.instant()
            val (updatedUser, newRefreshToken) = checkNotNull(
                transactionTemplate.execute {
                    val managedUser = userRepository.findByIdForUpdate(userId)
                        ?: throw InvalidCredentialsException()
                    if (!managedUser.isActive || !isCompanyActive(managedUser.companyId)) {
                        throw InvalidCredentialsException()
                    }
                    managedUser.passwordHash = encodedNewPassword
                    managedUser.mustChangePassword = false
                    managedUser.tokenVersion += 1L
                    managedUser.updatedAt = now
                    userRepository.save(managedUser)

                    userSessionInvalidator.invalidateUserSessions(managedUser.id, now)
                    managedUser to issueRefreshToken(managedUser.id, familyId = UUID.randomUUID(), now = now)
                }
            )

            return TokenPairResponse(
                accessToken = jwtService.generateAccessToken(updatedUser),
                refreshToken = newRefreshToken,
                expiresInSeconds = jwtService.accessTokenExpiresInSeconds()
            )
        } finally {
            if (!permitSettled) {
                loginRateLimiter.releaseChangePasswordOnUnexpectedError(userId)
            }
        }
    }

    private fun resolveLoginCandidate(
        isPlatformLogin: Boolean,
        normalizedSlug: String?,
        normalizedUsername: String?
    ): Pair<UserEntity, CompanyEntity?>? {
        if (normalizedUsername == null) return null
        return if (isPlatformLogin) {
            val platformUser = userRepository.findByCompanyIdIsNullAndUsername(normalizedUsername)
                ?.takeIf { it.role == UserRole.SUPER_ADMIN }
                ?: return null
            platformUser to null
        } else {
            val slug = normalizedSlug ?: return null
            val company = companyRepository.findBySlug(slug)?.takeIf { it.isActive } ?: return null
            val companyUser = userRepository.findByCompanyIdAndUsername(company.id, normalizedUsername) ?: return null
            companyUser to company
        }
    }

    private fun isCompanyActive(companyId: UUID?): Boolean =
        companyId == null || companyRepository.findById(companyId).orElse(null)?.isActive == true

    private fun issueRefreshToken(userId: UUID, familyId: UUID, now: Instant): String {
        val rawToken = refreshTokenGenerator.generateRawToken()
        val entity = RefreshTokenEntity(
            userId = userId,
            tokenHash = refreshTokenGenerator.sha256Hex(rawToken),
            familyId = familyId,
            expiresAt = now.plus(jwtProperties.refreshTokenTtl),
            createdAt = now
        )
        refreshTokenRepository.save(entity)
        return rawToken
    }
}
