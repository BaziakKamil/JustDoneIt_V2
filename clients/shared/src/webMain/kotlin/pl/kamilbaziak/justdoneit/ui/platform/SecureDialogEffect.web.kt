package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

actual val isScreenCaptureProtectionSupported: Boolean = false

@Composable
actual fun SecureDialogWindowEffect() {
    // Browsers do not expose a window FLAG_SECURE API.
}
