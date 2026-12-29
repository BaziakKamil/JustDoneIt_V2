/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun normalizeCompanySlug(rawSlug: String?): String? =
    rawSlug?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

/**
 * Remembers the last successfully used company code (`companySlug`) on the device so field
 * workers do not have to re-type it after sign-out or session expiry. Intentionally kept
 * outside `onSessionCleared`. `clearCompanySlug` is reserved for future "switch company" UX.
 */
interface CompanySlugStorage {
    val lastCompanySlug: StateFlow<String>
    suspend fun saveCompanySlug(slug: String)
    suspend fun clearCompanySlug()
}

class InMemoryCompanySlugStorage(
    initialSlug: String = ""
) : CompanySlugStorage {
    private val _lastCompanySlug = MutableStateFlow(normalizeCompanySlug(initialSlug).orEmpty())
    override val lastCompanySlug: StateFlow<String> = _lastCompanySlug.asStateFlow()

    override suspend fun saveCompanySlug(slug: String) {
        val normalized = normalizeCompanySlug(slug) ?: return
        _lastCompanySlug.value = normalized
    }

    override suspend fun clearCompanySlug() {
        _lastCompanySlug.value = ""
    }
}
