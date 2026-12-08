package pl.justdoneit.shared

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "idempotency_records")
class IdempotencyRecordEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 255)
    val idempotencyKey: String,

    @Column(name = "endpoint", nullable = false, updatable = false, length = 255)
    val endpoint: String,

    @Column(name = "request_hash", nullable = false, updatable = false, length = 128)
    val requestHash: String,

    @Column(name = "response_status", nullable = false, updatable = false)
    val responseStatus: Int,

    @Column(name = "response_body", nullable = false, updatable = false, columnDefinition = "TEXT")
    val responseBody: String,

    @Column(name = "expires_at", nullable = false, updatable = false)
    val expiresAt: Instant,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IdempotencyRecordEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
