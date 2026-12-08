package pl.justdoneit.shared

import jakarta.persistence.Column
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.PostLoad
import jakarta.persistence.PostPersist
import jakarta.persistence.Transient
import org.hibernate.proxy.HibernateProxy
import org.springframework.data.domain.Persistable
import java.util.UUID

@MappedSuperclass
abstract class BaseUuidEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private val id: UUID = UUID.randomUUID()
) : Persistable<UUID> {

    @Transient
    private var isNewEntity: Boolean = true

    override fun getId(): UUID = id

    override fun isNew(): Boolean = isNewEntity

    @PostLoad
    @PostPersist
    protected fun markNotNew() {
        isNewEntity = false
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null) return false
        val otherClass = if (other is HibernateProxy) other.hibernateLazyInitializer.persistentClass else other.javaClass
        val thisClass = if (this is HibernateProxy) this.hibernateLazyInitializer.persistentClass else this.javaClass
        if (thisClass != otherClass) return false
        val otherId = if (other is HibernateProxy) {
            other.hibernateLazyInitializer.identifier
        } else {
            (other as BaseUuidEntity).id
        }
        return id == otherId
    }

    override fun hashCode(): Int = id.hashCode()
}
