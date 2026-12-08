package pl.justdoneit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import pl.justdoneit.auth.RefreshTokenEntity
import pl.justdoneit.auth.RefreshTokenRepository
import pl.justdoneit.shared.IdempotencyRecordEntity
import pl.justdoneit.shared.IdempotencyRecordRepository
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import pl.justdoneit.user.UserRole
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ApplicationBootstrapIntegrationTest {

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:17-alpine")
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @Autowired
    private lateinit var idempotencyRecordRepository: IdempotencyRecordRepository

    @Test
    fun `exposes swagger ui and openapi docs`() {
        mockMvc.get("/swagger-ui.html")
            .andExpect {
                status { is3xxRedirection() }
            }

        mockMvc.get("/v3/api-docs")
            .andExpect {
                status { isOk() }
                jsonPath("$.info.title") { value("JustDoneIt API") }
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
        val user = userRepository.save(
            UserEntity(
                fullName = "Jan Kowalski",
                phone = "+48500100200",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = "hashed-password-placeholder"
            )
        )

        val fetchedUser = userRepository.findByPhone("+48500100200")
        assertNotNull(fetchedUser)
        assertEquals(user.id, fetchedUser?.id)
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
}
