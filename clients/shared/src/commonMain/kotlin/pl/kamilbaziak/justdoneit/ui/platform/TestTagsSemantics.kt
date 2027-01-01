/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.ui.Modifier

/**
 * Exposes Compose `testTag` values as platform accessibility resource IDs on Android (including
 * separate dialog, bottom sheet, and popup windows). No-op on iOS and Web.
 */
expect fun Modifier.enableTestTagsAsResourceId(): Modifier
