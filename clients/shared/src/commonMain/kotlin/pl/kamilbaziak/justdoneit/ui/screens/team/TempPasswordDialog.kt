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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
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
    var copyFeedback by remember(data.userId, data.temporaryPassword) { mutableStateOf<String?>(null) }
    var copiedSuccessfully by remember(data.userId, data.temporaryPassword) { mutableStateOf(false) }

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
                contentDescription = "Uwaga",
                tint = JustDoneItTheme.extendedColors.materialOpen.content
            )
        },
        title = {
            Text(
                text = data.title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Przekaż poniższe hasło tymczasowe użytkownikowi ${data.fullName} (@${data.username}). Jest wyświetlane tylko raz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = colors.surfaceVariant,
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    SelectionContainer {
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
                                .padding(horizontal = 14.dp, vertical = 16.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val ok = copySecret("Hasło tymczasowe JustDoneIt", data.temporaryPassword)
                        copiedSuccessfully = ok
                        copyFeedback = if (ok) {
                            "Skopiowano do schowka."
                        } else {
                            "Schowek jest niedostępny — zaznacz i skopiuj hasło ręcznie."
                        }
                    },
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
                        text = if (copiedSuccessfully) "Skopiowano" else "Kopiuj hasło",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                copyFeedback?.let { feedback ->
                    InlineInfoBanner(message = feedback)
                }

                Text(
                    text = if (isScreenCaptureProtectionSupported) {
                        "Zrzuty ekranu są zablokowane podczas wyświetlania tego okna."
                    } else {
                        "Nie wykonuj zrzutów ekranu — hasło jest wyświetlane tylko raz."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Zamknij", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}
