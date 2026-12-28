package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

actual val isScreenCaptureProtectionSupported: Boolean = false

@Composable
actual fun SecureDialogWindowEffect() {
    // No equivalent FLAG_SECURE window API in Compose iOS host.
}
