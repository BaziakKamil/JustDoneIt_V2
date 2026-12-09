package pl.justdoneit.auth

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.config.JwtProperties
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val jwtService: JwtService,
    private val refreshTokenGenerator: RefreshTokenGenerator,
    private val jwtProperties: JwtProperties,
    private val loginRateLimiter: LoginRateLimiter,
    private val userSessionService: UserSessionService,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    private val dummyPasswordHash: String =
        checkNotNull(passwordEncoder.encode("justdoneit-timing-equalizer-placeholder"))

    fun login(request: LoginRequest, clientIp: String): AuthTokenResponse {
        val normalizedPhone = phoneNumberNormalizer.normalizeOrNull(request.phone)
        val rateLimitPhoneKey = normalizedPhone ?: request.phone.trim().lowercase()
        loginRateLimiter.acquirePermit(clientIp, rateLimitPhoneKey)

        var permitSettled = false
        try {
            val user = normalizedPhone?.let { userRepository.findByPhone(it) }

            if (user == null || exceedsBcryptByteLimit(request.password)) {
                passwordEncoder.matches("timing-equalizer", dummyPasswordHash)
                loginRateLimiter.recordFailure(clientIp, rateLimitPhoneKey)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            if (!passwordEncoder.matches(request.password, user.passwordHash) || !user.isActive) {
                loginRateLimiter.recordFailure(clientIp, rateLimitPhoneKey)
                permitSettled = true
                throw InvalidCredentialsException()
            }

            loginRateLimiter.recordSuccess(clientIp, rateLimitPhoneKey)
            permitSettled = true

            val now = clock.instant()
            val accessToken = jwtService.generateAccessToken(user)
            val rawRefreshToken = checkNotNull(
                transactionTemplate.execute {
                    issueRefreshToken(user.id, familyId = UUID.randomUUID(), now = now)
                }
            )

            return AuthTokenResponse(
                accessToken = accessToken,
                refreshToken = rawRefreshToken,
                expiresInSeconds = jwtService.accessTokenExpiresInSeconds(),
                user = user.toProfileResponse()
            )
        } finally {
            if (!permitSettled) {
                loginRateLimiter.releaseOnUnexpectedError(clientIp, rateLimitPhoneKey)
            }
        }
    }

    @Transactional(noRollbackFor = [InvalidTokenException::class])
    fun refresh(request: RefreshRequest): TokenPairResponse {
        val tokenHash = refreshTokenGenerator.sha256Hex(request.refreshToken)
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

        val user = userRepository.findById(storedToken.userId).orElse(null)
        if (user == null || !user.isActive) {
            userSessionService.invalidateUserSessions(storedToken.userId, now)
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
    fun logout(request: LogoutRequest) {
        val tokenHash = refreshTokenGenerator.sha256Hex(request.refreshToken)
        val storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash) ?: return
        if (storedToken.revokedAt == null) {
            storedToken.revokedAt = clock.instant()
            refreshTokenRepository.save(storedToken)
        }
    }

    @Transactional
    fun changePassword(userId: UUID, request: ChangePasswordRequest) {
        val user = userRepository.findById(userId).orElseThrow { InvalidCredentialsException() }
        if (!user.isActive) {
            throw InvalidCredentialsException()
        }
        if (exceedsBcryptByteLimit(request.currentPassword) ||
            !passwordEncoder.matches(request.currentPassword, user.passwordHash)
        ) {
            throw InvalidCurrentPasswordException()
        }
        if (request.newPassword == request.currentPassword) {
            throw NewPasswordSameAsCurrentException()
        }

        val now = clock.instant()
        user.passwordHash = checkNotNull(passwordEncoder.encode(request.newPassword))
        user.mustChangePassword = false
        user.updatedAt = now
        userRepository.save(user)

        userSessionService.invalidateUserSessions(user.id, now)
    }

    private fun exceedsBcryptByteLimit(rawPassword: String): Boolean =
        rawPassword.toByteArray(Charsets.UTF_8).size > PasswordLimits.BCRYPT_MAX_BYTES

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
