package pl.justdoneit.shared

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.time.Clock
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
    private val clock: Clock,
    private val idempotencyProperties: IdempotencyProperties
) {
    fun hasActiveRecord(userId: UUID, endpoint: String, rawKey: String): Boolean {
        val normalizedKey = validateKey(rawKey)
        val existing = idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
            userId = userId,
            endpoint = endpoint,
            idempotencyKey = normalizedKey
        ) ?: return false
        return existing.expiresAt.isAfter(clock.instant())
    }

    fun <T : Any> tryReplay(
        userId: UUID,
        endpoint: String,
        rawKey: String,
        requestPayload: Any,
        responseType: Class<T>
    ): IdempotentExecutionResult<T>? {
        val normalizedKey = validateKey(rawKey)
        val existing = idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
            userId = userId,
            endpoint = endpoint,
            idempotencyKey = normalizedKey
        ) ?: return null
        if (!existing.expiresAt.isAfter(clock.instant())) {
            return null
        }
        val requestHash = sha256Hex(objectMapper.writeValueAsString(requestPayload))
        return replayOrThrow(existing, requestHash, responseType)
    }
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
                            expiresAt = now.plus(idempotencyProperties.ttl),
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

    fun validateKey(rawKey: String): String {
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

    private fun sha256Hex(value: String): String = CryptoHashing.sha256Hex(value)

    companion object {
        private const val MAX_KEY_LENGTH = 255
    }
}
