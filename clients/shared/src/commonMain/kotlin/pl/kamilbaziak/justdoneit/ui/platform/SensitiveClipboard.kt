/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

/**
 * Returns a platform-aware callback that copies a sensitive secret (such as a one-time
 * temporary password) to the clipboard with OS-appropriate sensitivity/expiration metadata.
 * Returns `true` when copied successfully, or `false` when the platform requires manual copy.
 */
@Composable
expect fun rememberSensitiveClipboardCopier(): (label: String, secret: String) -> Boolean
