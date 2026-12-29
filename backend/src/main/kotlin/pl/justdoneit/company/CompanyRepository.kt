package pl.justdoneit.company

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface CompanyRepository : JpaRepository<CompanyEntity, UUID> {
    fun findBySlug(slug: String): CompanyEntity?

    fun existsBySlug(slug: String): Boolean

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CompanyEntity c WHERE c.id = :id")
    fun findByIdForUpdate(id: UUID): CompanyEntity?

    @Query(
        """
        SELECT c FROM CompanyEntity c
        WHERE (:isActive IS NULL OR c.isActive = :isActive)
          AND (
            :hasSearch = FALSE
            OR LOWER(c.name) LIKE :searchPattern ESCAPE '\'
            OR LOWER(c.slug) LIKE :searchPattern ESCAPE '\'
          )
        """
    )
    fun searchCompanies(
        isActive: Boolean?,
        hasSearch: Boolean,
        searchPattern: String,
        pageable: Pageable
    ): Page<CompanyEntity>
}
