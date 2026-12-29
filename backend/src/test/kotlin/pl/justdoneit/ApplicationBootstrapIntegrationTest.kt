package pl.justdoneit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.auth.RefreshTokenEntity
import pl.justdoneit.auth.RefreshTokenRepository
import pl.justdoneit.shared.IdempotencyRecordEntity
import pl.justdoneit.shared.IdempotencyRecordRepository
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class ApplicationBootstrapIntegrationTest : IntegrationTestBase() {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @Autowired
    private lateinit var idempotencyRecordRepository: IdempotencyRecordRepository

    @Test
    fun `exposes swagger ui and openapi docs publicly`() {
        mockMvc.get("/swagger-ui.html")
            .andExpect {
                status { is3xxRedirection() }
                header { string(HttpHeaders.LOCATION, "/swagger-ui/index.html") }
            }

        mockMvc.get("/swagger-ui/index.html")
            .andExpect {
                status { isOk() }
                content { contentTypeCompatibleWith(MediaType.TEXT_HTML) }
            }

        mockMvc.get("/v3/api-docs")
            .andExpect {
                status { isOk() }
                jsonPath("$.info.title") { value("JustDoneIt API") }
                jsonPath("$.components.securitySchemes.bearerAuth.scheme") { value("bearer") }
                jsonPath("$.paths['/api/v1/auth/login']") { exists() }
            }
    }

    @Test
    fun `exposes actuator health endpoint`() {
        mockMvc.get("/actuator/health")
            .andExpect {
                status { isOk() }
                jsonPath("$.status") { value("UP") }
            }
    }

    @Test
    @Transactional
    fun `persists v1 entities and queries repositories`() {
        val company = ensureTestCompany()
        val user = userRepository.save(
            UserEntity(
                companyId = company.id,
                username = "j.kowalski",
                fullName = "Jan Kowalski",
                email = "jan@justdoneit.pl",
                phone = "+48500100200",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = "hashed-password-placeholder"
            )
        )

        val fetchedUser = userRepository.findByCompanyIdAndUsername(company.id, "j.kowalski")
        assertNotNull(fetchedUser)
        assertEquals(user.id, fetchedUser?.id)
        assertEquals(user.id, userRepository.findIdByCompanyIdAndEmail(company.id, "jan@justdoneit.pl"))
        assertEquals(user.id, userRepository.findIdByCompanyIdAndPhone(company.id, "+48500100200"))
        assertEquals(false, fetchedUser?.mustChangePassword)
        assertEquals(true, fetchedUser?.isActive)

        val now = Instant.now()
        val familyId = UUID.randomUUID()
        val refreshToken = refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = user.id,
                tokenHash = "sha256-sample-hash",
                familyId = familyId,
                expiresAt = now.plus(30, ChronoUnit.DAYS),
                createdAt = now
            )
        )

        assertEquals(refreshToken.id, refreshTokenRepository.findByTokenHash("sha256-sample-hash")?.id)
        assertEquals(1, refreshTokenRepository.findAllByFamilyId(familyId).size)
        assertEquals(1, refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.id).size)

        val record = idempotencyRecordRepository.save(
            IdempotencyRecordEntity(
                userId = user.id,
                idempotencyKey = "idem-key-1",
                endpoint = "POST /api/v1/projects/1/comments",
                requestHash = "sha256-request-hash",
                responseStatus = 201,
                responseBody = """{"id":"1"}""",
                expiresAt = now.plus(24, ChronoUnit.HOURS),
                createdAt = now
            )
        )

        val fetchedRecord = idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
            userId = user.id,
            endpoint = "POST /api/v1/projects/1/comments",
            idempotencyKey = "idem-key-1"
        )
        assertEquals(record.id, fetchedRecord?.id)
    }

    @Test
    @Transactional
    fun `enforces unique phone constraint on users`() {
        val company = ensureTestCompany()
        userRepository.saveAndFlush(
            UserEntity(
                companyId = company.id,
                username = "p.zielinski",
                fullName = "Piotr Zielinski",
                phone = "+48500300400",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = "hash"
            )
        )

        assertThrows(DataIntegrityViolationException::class.java) {
            userRepository.saveAndFlush(
                UserEntity(
                    companyId = company.id,
                    username = "p.duplikat",
                    fullName = "Duplikat",
                    phone = "+48500300400",
                    specialization = "elektryk",
                    role = UserRole.WORKER,
                    passwordHash = "hash"
                )
            )
        }
    }

    @Test
    @Transactional
    fun `enforces unique token_hash constraint on refresh_tokens`() {
        val company = ensureTestCompany()
        val now = Instant.now()
        val user = userRepository.saveAndFlush(
            UserEntity(
                companyId = company.id,
                username = "p.zielinski2",
                fullName = "Piotr Zielinski",
                phone = "+48500300401",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = "hash"
            )
        )

        refreshTokenRepository.saveAndFlush(
            RefreshTokenEntity(
                userId = user.id,
                tokenHash = "unique-token-hash",
                familyId = UUID.randomUUID(),
                expiresAt = now.plus(30, ChronoUnit.DAYS),
                createdAt = now
            )
        )
        assertThrows(DataIntegrityViolationException::class.java) {
            refreshTokenRepository.saveAndFlush(
                RefreshTokenEntity(
                    userId = user.id,
                    tokenHash = "unique-token-hash",
                    familyId = UUID.randomUUID(),
                    expiresAt = now.plus(30, ChronoUnit.DAYS),
                    createdAt = now
                )
            )
        }
    }

    @Test
    @Transactional
    fun `enforces unique composite constraint on idempotency_records`() {
        val company = ensureTestCompany()
        val now = Instant.now()
        val user = userRepository.saveAndFlush(
            UserEntity(
                companyId = company.id,
                username = "p.zielinski3",
                fullName = "Piotr Zielinski",
                phone = "+48500300402",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = "hash"
            )
        )

        idempotencyRecordRepository.saveAndFlush(
            IdempotencyRecordEntity(
                userId = user.id,
                idempotencyKey = "dup-key",
                endpoint = "POST /api/v1/projects/1/material-requests",
                requestHash = "req-hash",
                responseStatus = 201,
                responseBody = "{}",
                expiresAt = now.plus(24, ChronoUnit.HOURS),
                createdAt = now
            )
        )
        assertThrows(DataIntegrityViolationException::class.java) {
            idempotencyRecordRepository.saveAndFlush(
                IdempotencyRecordEntity(
                    userId = user.id,
                    idempotencyKey = "dup-key",
                    endpoint = "POST /api/v1/projects/1/material-requests",
                    requestHash = "req-hash-2",
                    responseStatus = 201,
                    responseBody = "{}",
                    expiresAt = now.plus(24, ChronoUnit.HOURS),
                    createdAt = now
                )
            )
        }
    }
}
