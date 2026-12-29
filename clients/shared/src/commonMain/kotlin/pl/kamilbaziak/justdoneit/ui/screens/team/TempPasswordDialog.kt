/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_close
import justdoneit.shared.generated.resources.common_warning_icon_description
import justdoneit.shared.generated.resources.team_temp_password_body
import justdoneit.shared.generated.resources.team_temp_password_clipboard_label
import justdoneit.shared.generated.resources.team_temp_password_copied_button
import justdoneit.shared.generated.resources.team_temp_password_copied_snackbar
import justdoneit.shared.generated.resources.team_temp_password_copy_button
import justdoneit.shared.generated.resources.team_temp_password_copy_unavailable
import justdoneit.shared.generated.resources.team_temp_password_manual_security_note
import justdoneit.shared.generated.resources.team_temp_password_reset_title
import justdoneit.shared.generated.resources.team_temp_password_secure_note
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.platform.SecureDialogWindowEffect
import pl.kamilbaziak.justdoneit.ui.platform.isScreenCaptureProtectionSupported
import pl.kamilbaziak.justdoneit.ui.platform.rememberSensitiveClipboardCopier
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.TempPasswordDialogData

@Composable
fun TempPasswordDialog(
    data: TempPasswordDialogData?,
    onDismiss: () -> Unit
) {
    if (data == null) return

    val colors = MaterialTheme.colorScheme
    val copySecret = rememberSensitiveClipboardCopier()
    val clipboardLabel = stringResource(Res.string.team_temp_password_clipboard_label)
    var copyFeedback by remember(data.userId, data.temporaryPassword) { mutableStateOf<UiText?>(null) }
    var copiedSuccessfully by remember(data.userId, data.temporaryPassword) { mutableStateOf(false) }
    var copyFailed by remember(data.userId, data.temporaryPassword) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = colors.surface,
        icon = {
            // Apply FLAG_SECURE inside dialog content so dialogWindow resolves properly.
            SecureDialogWindowEffect()
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = stringResource(Res.string.common_warning_icon_description),
                tint = JustDoneItTheme.extendedColors.materialOpen.content
            )
        },
        title = {
            Text(
                text = data.title.asString(),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface
            )
        },
        text = {
            TempPasswordDialogBody(
                data = data,
                copiedSuccessfully = copiedSuccessfully,
                allowManualSelection = !isScreenCaptureProtectionSupported || copyFailed,
                copyFeedback = copyFeedback?.asString(),
                onCopyClick = {
                    val didCopySecret = copySecret(clipboardLabel, data.temporaryPassword)
                    copiedSuccessfully = didCopySecret
                    copyFailed = !didCopySecret
                    copyFeedback = UiText.StringResourceText(
                        if (didCopySecret) {
                            Res.string.team_temp_password_copied_snackbar
                        } else {
                            Res.string.team_temp_password_copy_unavailable
                        }
                    )
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(Res.string.common_close), style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
private fun TempPasswordDialogBody(
    data: TempPasswordDialogData,
    copiedSuccessfully: Boolean,
    allowManualSelection: Boolean,
    copyFeedback: String?,
    onCopyClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(Res.string.team_temp_password_body, data.fullName, data.username),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = colors.surfaceVariant,
            border = BorderStroke(1.dp, colors.outline)
        ) {
            val passwordText: @Composable () -> Unit = {
                Text(
                    text = data.temporaryPassword,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
            }
            // Only allow raw selection fallback when protected clipboard copy is unavailable or failed.
            if (allowManualSelection) {
                SelectionContainer { passwordText() }
            } else {
                passwordText()
            }
        }

        OutlinedButton(
            onClick = onCopyClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = if (copiedSuccessfully) {
                    Icons.Rounded.Check
                } else {
                    Icons.Rounded.ContentCopy
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(
                    if (copiedSuccessfully) {
                        Res.string.team_temp_password_copied_button
                    } else {
                        Res.string.team_temp_password_copy_button
                    }
                ),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        if (copyFeedback != null) {
            InlineInfoBanner(message = copyFeedback)
        }

        Text(
            text = stringResource(
                if (isScreenCaptureProtectionSupported) {
                    Res.string.team_temp_password_secure_note
                } else {
                    Res.string.team_temp_password_manual_security_note
                }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
    }
}

private val previewTempPasswordData = TempPasswordDialogData(
    userId = "user-1",
    username = "t.nowak",
    fullName = "Tomasz Nowak",
    temporaryPassword = "Temp-Sample-9X2K",
    title = UiText.StringResourceText(Res.string.team_temp_password_reset_title)
)

@PreviewLightDark
@Composable
private fun TempPasswordDialogPreview() {
    JustDoneItTheme {
        Surface {
            TempPasswordDialogBody(
                data = previewTempPasswordData,
                copiedSuccessfully = false,
                allowManualSelection = false,
                copyFeedback = null,
                onCopyClick = {}
            )
        }
    }
}
