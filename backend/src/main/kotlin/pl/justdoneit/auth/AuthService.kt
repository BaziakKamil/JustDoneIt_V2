package pl.justdoneit.auth

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.UserRepository
import pl.justdoneit.user.toProfileResponse
import java.time.Clock
import java.time.Instant
import java.util.Locale
import java.util.UUID

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val usernameNormalizer: UsernameNormalizer,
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
        val normalizedUsername = usernameNormalizer.normalizeOrNull(request.username)
        val isNormalizedUsername = normalizedUsername != null
        val rateLimitUsernameKey = normalizedUsername ?: request.username.trim().lowercase(Locale.ROOT)
        loginRateLimiter.acquireLoginPermit(clientIp, rateLimitUsernameKey, isNormalizedUsername)

        var permitSettled = false
        try {
            val user = normalizedUsername?.let { userRepository.findByUsername(it) }

            if (user == null || PasswordPolicy.exceedsBcryptByteLimit(request.password)) {
                passwordEncoder.matches("timing-equalizer", dummyPasswordHash)
                loginRateLimiter.recordLoginFailure(clientIp, rateLimitUsernameKey, isNormalizedUsername)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            if (!passwordEncoder.matches(request.password, user.passwordHash) || !user.isActive) {
                loginRateLimiter.recordLoginFailure(clientIp, rateLimitUsernameKey, isNormalizedUsername)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            loginRateLimiter.recordLoginSuccess(clientIp, rateLimitUsernameKey, isNormalizedUsername)
            permitSettled = true

            val now = clock.instant()
            val (freshUser, rawRefreshToken) = checkNotNull(
                transactionTemplate.execute {
                    val lockedUser = userRepository.findByIdForUpdate(user.id)
                        ?: throw InvalidCredentialsException()
                    if (!lockedUser.isActive || lockedUser.tokenVersion != user.tokenVersion) {
                        throw InvalidCredentialsException()
                    }
                    lockedUser to issueRefreshToken(lockedUser.id, familyId = UUID.randomUUID(), now = now)
                }
            )
            val accessToken = jwtService.generateAccessToken(freshUser)

            return AuthTokenResponse(
                accessToken = accessToken,
                refreshToken = rawRefreshToken,
                expiresInSeconds = jwtService.accessTokenExpiresInSeconds(),
                user = freshUser.toProfileResponse()
            )
        } finally {
            if (!permitSettled) {
                loginRateLimiter.releaseLoginOnUnexpectedError(clientIp, rateLimitUsernameKey, isNormalizedUsername)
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

        if (user == null || !user.isActive) {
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
            if (!user.isActive) {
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
                    if (!managedUser.isActive) {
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
