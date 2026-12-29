/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Generates unique values for the HTTP `Idempotency-Key` header on mutating endpoints
 * (`POST .../material-requests`, `POST .../comments`), allowing safe client retries without
 * duplicating records on the backend.
 */
fun interface IdempotencyKeyGenerator {
    fun generate(): String
}

object UuidIdempotencyKeyGenerator : IdempotencyKeyGenerator {
    @OptIn(ExperimentalUuidApi::class)
    override fun generate(): String = Uuid.random().toString()
}

object ApiHeaders {
    const val IDEMPOTENCY_KEY = "Idempotency-Key"
}
