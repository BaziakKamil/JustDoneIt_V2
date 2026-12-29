package pl.justdoneit.shared

import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import java.time.Instant

data class PageResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
    val serverTime: Instant? = null
)

fun <T : Any> Page<T>.toPageResponse(serverTime: Instant? = null): PageResponse<T> = PageResponse(
    content = content,
    page = number,
    size = size,
    totalElements = totalElements,
    totalPages = totalPages,
    serverTime = serverTime
)

object PageRequestFactory {
    const val DEFAULT_PAGE = 0
    const val DEFAULT_SIZE = 20
    const val MAX_SIZE = 100

    fun create(
        page: Int?,
        size: Int?,
        sort: String?,
        defaultSort: Sort,
        allowedSortFields: Set<String>
    ): Pageable {
        val resolvedPage = page ?: DEFAULT_PAGE
        val resolvedSize = size ?: DEFAULT_SIZE
        val errors = mutableMapOf<String, String>()

        if (resolvedPage < 0) {
            errors["page"] = "Page index must not be negative"
        }
        if (resolvedSize !in 1..MAX_SIZE) {
            errors["size"] = "Page size must be between 1 and $MAX_SIZE"
        }

        val resolvedSort = if (sort.isNullOrBlank()) {
            defaultSort
        } else {
            parseSort(sort, allowedSortFields, errors) ?: defaultSort
        }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        return PageRequest.of(resolvedPage, resolvedSize, resolvedSort)
    }

    private fun parseSort(
        rawSort: String,
        allowedSortFields: Set<String>,
        errors: MutableMap<String, String>
    ): Sort? {
        if (rawSort.length > MAX_SORT_LENGTH) {
            errors["sort"] = "Sort parameter is too long"
            return null
        }
        val parts = rawSort.split(",").map { it.trim() }
        val property = parts[0]
        if (property !in allowedSortFields) {
            errors["sort"] = "Unsupported sort field. Allowed: ${allowedSortFields.sorted().joinToString(", ")}"
            return null
        }

        val direction = when {
            parts.size == 1 || parts[1].isEmpty() -> Sort.Direction.ASC
            parts.size == 2 -> Sort.Direction.fromOptionalString(parts[1]).orElseGet {
                errors["sort"] = "Invalid sort direction. Use 'asc' or 'desc'"
                null
            }
            else -> {
                errors["sort"] = "Invalid sort format. Expected 'field,asc|desc'"
                null
            }
        } ?: return null

        return Sort.by(direction, property)
    }

    private const val MAX_SORT_LENGTH = 64
}
