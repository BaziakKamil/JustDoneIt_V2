package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.data.domain.Sort

class PageRequestFactoryTest {

    private val defaultSort = Sort.by(Sort.Direction.DESC, "createdAt")
    private val allowedFields = setOf("createdAt", "fullName")

    @Test
    fun `applies defaults when parameters are omitted`() {
        val pageable = PageRequestFactory.create(null, null, null, defaultSort, allowedFields)

        assertEquals(0, pageable.pageNumber)
        assertEquals(20, pageable.pageSize)
        assertEquals(defaultSort, pageable.sort)
    }

    @Test
    fun `parses valid sort field and direction`() {
        val pageable = PageRequestFactory.create(1, 50, "fullName,asc", defaultSort, allowedFields)

        assertEquals(1, pageable.pageNumber)
        assertEquals(50, pageable.pageSize)
        assertEquals(Sort.by(Sort.Direction.ASC, "fullName"), pageable.sort)
    }

    @Test
    fun `handles boundary page sizes and default sort direction`() {
        val maxPage = PageRequestFactory.create(0, 100, "fullName", defaultSort, allowedFields)
        assertEquals(100, maxPage.pageSize)
        assertEquals(Sort.by(Sort.Direction.ASC, "fullName"), maxPage.sort)

        assertThrows(ValidationException::class.java) {
            PageRequestFactory.create(0, 0, null, defaultSort, allowedFields)
        }
        assertThrows(ValidationException::class.java) {
            PageRequestFactory.create(0, 20, "fullName,invalid", defaultSort, allowedFields)
        }
        assertThrows(ValidationException::class.java) {
            PageRequestFactory.create(0, 20, "fullName,asc,extra", defaultSort, allowedFields)
        }
        assertThrows(ValidationException::class.java) {
            PageRequestFactory.create(0, 20, "a".repeat(65), defaultSort, allowedFields)
        }
    }

    @Test
    fun `rejects negative page, out-of-range size, and disallowed sort fields`() {
        val ex = assertThrows(ValidationException::class.java) {
            PageRequestFactory.create(-1, 101, "passwordHash,desc", defaultSort, allowedFields)
        }

        assertEquals(setOf("page", "size", "sort"), ex.fieldErrors?.keys)
    }
}
