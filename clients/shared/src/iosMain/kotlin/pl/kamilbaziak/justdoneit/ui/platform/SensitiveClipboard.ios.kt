/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly

private const val SECRET_EXPIRATION_SECONDS = 60.0

@Composable
actual fun rememberSensitiveClipboardCopier(): (label: String, secret: String) -> Boolean = remember {
    { _, secret ->
        val expiration = NSDate.dateWithTimeIntervalSinceNow(SECRET_EXPIRATION_SECONDS)
        val item: Map<Any?, Any> = mapOf("public.utf8-plain-text" to secret)
        val options: Map<Any?, Any> = mapOf(
            UIPasteboardOptionLocalOnly to true,
            UIPasteboardOptionExpirationDate to expiration
        )
        UIPasteboard.generalPasteboard.setItems(
            items = listOf(item),
            options = options
        )
        true
    }
}
