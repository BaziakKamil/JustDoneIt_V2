package pl.justdoneit.shared

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.HexFormat
import java.util.UUID

data class IdempotentExecutionResult<T>(
    val body: T,
    val statusCode: Int
)

@Service
class IdempotencyService(
    private val idempotencyRecordRepository: IdempotencyRecordRepository,
    private val objectMapper: ObjectMapper,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    fun <T : Any> execute(
        userId: UUID,
        endpoint: String,
        rawKey: String?,
        requestPayload: Any,
        responseType: Class<T>,
        successStatus: Int,
        preCheck: () -> Unit = {},
        action: () -> T
    ): IdempotentExecutionResult<T> {
        check(!TransactionSynchronizationManager.isActualTransactionActive()) {
            "IdempotencyService.execute must not be called inside an active transaction"
        }

        if (rawKey == null) {
            val result = checkNotNull(transactionTemplate.execute { action() })
            return IdempotentExecutionResult(result, successStatus)
        }

        val normalizedKey = validateKey(rawKey)
        val requestHash = sha256Hex(objectMapper.writeValueAsString(requestPayload))

        // Run authorization preCheck OUTSIDE the write transaction so Hibernate L1 cache
        // stays empty and action()'s FOR UPDATE lock always hydrates fresh committed state
        preCheck()

        return try {
            checkNotNull(
                transactionTemplate.execute {
                    val now = clock.instant()
                    val existing = idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
                        userId = userId,
                        endpoint = endpoint,
                        idempotencyKey = normalizedKey
                    )
                    if (existing != null) {
                        if (existing.expiresAt.isAfter(now)) {
                            return@execute replayOrThrow(existing, requestHash, responseType)
                        }
                        idempotencyRecordRepository.deleteByIdAndExpiresAtLessThanEqual(existing.id, now)
                    }

                    val body = action()
                    idempotencyRecordRepository.saveAndFlush(
                        IdempotencyRecordEntity(
                            userId = userId,
                            idempotencyKey = normalizedKey,
                            endpoint = endpoint,
                            requestHash = requestHash,
                            responseStatus = successStatus,
                            responseBody = objectMapper.writeValueAsString(body),
                            expiresAt = now.plus(RECORD_TTL),
                            createdAt = now
                        )
                    )
                    IdempotentExecutionResult(body, successStatus)
                }
            )
        } catch (ex: DataIntegrityViolationException) {
            preCheck()
            val existing = idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
                userId = userId,
                endpoint = endpoint,
                idempotencyKey = normalizedKey
            )?.takeIf { it.expiresAt.isAfter(clock.instant()) } ?: throw ex
            replayOrThrow(existing, requestHash, responseType)
        }
    }

    private fun <T : Any> replayOrThrow(
        existing: IdempotencyRecordEntity,
        requestHash: String,
        responseType: Class<T>
    ): IdempotentExecutionResult<T> {
        if (existing.requestHash != requestHash) {
            throw ConflictException(
                code = ErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD,
                message = "Idempotency-Key was already used with a different request payload"
            )
        }
        val body = objectMapper.readValue(existing.responseBody, responseType)
        return IdempotentExecutionResult(body, existing.responseStatus)
    }

    private fun validateKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            throw ValidationException(mapOf("Idempotency-Key" to "Idempotency-Key header must not be blank"))
        }
        if (trimmed.length > MAX_KEY_LENGTH) {
            throw ValidationException(mapOf("Idempotency-Key" to "Idempotency-Key must not exceed $MAX_KEY_LENGTH characters"))
        }
        if (trimmed.any { it.isISOControl() }) {
            throw ValidationException(mapOf("Idempotency-Key" to "Idempotency-Key contains invalid characters"))
        }
        return trimmed
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return HexFormat.of().formatHex(digest)
    }

    companion object {
        private const val MAX_KEY_LENGTH = 255
        private val RECORD_TTL: Duration = Duration.ofHours(24)
    }
}
