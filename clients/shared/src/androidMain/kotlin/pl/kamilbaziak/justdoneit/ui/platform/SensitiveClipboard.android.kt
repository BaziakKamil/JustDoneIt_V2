/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private const val LEGACY_EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

@Composable
actual fun rememberSensitiveClipboardCopier(): (label: String, secret: String) -> Boolean {
    val context = LocalContext.current
    return remember(context) {
        { label, secret ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard == null) {
                false
            } else {
                val clip = ClipData.newPlainText(label, secret)
                val extras = PersistableBundle().apply {
                    val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ClipDescription.EXTRA_IS_SENSITIVE
                    } else {
                        LEGACY_EXTRA_IS_SENSITIVE
                    }
                    putBoolean(key, true)
                }
                clip.description.extras = extras
                runCatching { clipboard.setPrimaryClip(clip) }.isSuccess
            }
        }
    }
}
