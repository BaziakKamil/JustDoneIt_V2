/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

enum class SnackbarTone {
    INFO,
    SUCCESS,
    ERROR
}

class JustDoneItSnackbarVisuals(
    override val message: String,
    val tone: SnackbarTone = SnackbarTone.INFO,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short
) : SnackbarVisuals

suspend fun SnackbarHostState.showJustDoneItSnackbar(
    message: String,
    tone: SnackbarTone = SnackbarTone.INFO,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration = SnackbarDuration.Short
): SnackbarResult = showSnackbar(
    JustDoneItSnackbarVisuals(
        message = message,
        tone = tone,
        actionLabel = actionLabel,
        withDismissAction = withDismissAction,
        duration = duration
    )
)

@Composable
fun AdaptiveBottomSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val extendedColors = JustDoneItTheme.extendedColors
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    ) { data ->
        val tone = (data.visuals as? JustDoneItSnackbarVisuals)?.tone ?: SnackbarTone.INFO
        val containerColor = when (tone) {
            SnackbarTone.INFO -> extendedColors.snackbarInfoContainer
            SnackbarTone.SUCCESS -> extendedColors.snackbarSuccessContainer
            SnackbarTone.ERROR -> extendedColors.snackbarErrorContainer
        }
        Snackbar(
            snackbarData = data,
            shape = MaterialTheme.shapes.medium,
            containerColor = containerColor,
            contentColor = extendedColors.snackbarContent,
            actionColor = extendedColors.snackbarContent,
            actionContentColor = extendedColors.snackbarContent,
            dismissActionContentColor = extendedColors.snackbarContent
        )
    }
}

@PreviewLightDark
@Composable
private fun AdaptiveBottomSnackbarHostPreview() {
    JustDoneItTheme {
        Surface {
            Snackbar(
                containerColor = JustDoneItTheme.extendedColors.snackbarSuccessContainer,
                contentColor = JustDoneItTheme.extendedColors.snackbarContent,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.padding(16.dp)
            ) {
                androidx.compose.material3.Text("Projekt został zapisany.")
            }
        }
    }
}
