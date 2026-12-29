/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import io.ktor.http.URLBuilder
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.appendValidatedSegments

/**
 * Builds the validated attachment content download URL under [ApiClientConfig.normalizedBaseUrl],
 * rejecting path traversal or blank segments.
 */
fun buildAttachmentContentUrl(
    config: ApiClientConfig,
    projectId: String,
    attachmentId: String
): String = URLBuilder(config.normalizedBaseUrl).apply {
    appendValidatedSegments("projects", projectId, "attachments", attachmentId, "content")
}.buildString()
