/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

@Composable
actual fun SecureDialogWindowEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        val activityWindow = view.context.findActivity()?.window

        val dialogHadSecure = dialogWindow?.let {
            (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } ?: false
        val activityHadSecure = activityWindow?.let {
            (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } ?: false

        dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (!activityHadSecure) {
            activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        onDispose {
            if (!dialogHadSecure) {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            if (!activityHadSecure) {
                activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

actual val isScreenCaptureProtectionSupported: Boolean = true

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
