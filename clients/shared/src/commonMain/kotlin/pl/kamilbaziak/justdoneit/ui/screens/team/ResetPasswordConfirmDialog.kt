/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_cancel
import justdoneit.shared.generated.resources.team_reset_confirm_action
import justdoneit.shared.generated.resources.team_reset_confirm_body
import justdoneit.shared.generated.resources.team_reset_confirm_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun ResetPasswordConfirmDialog(
    targetUser: UserProfile,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = stringResource(Res.string.team_reset_confirm_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = stringResource(
                    Res.string.team_reset_confirm_body,
                    targetUser.fullName,
                    targetUser.username
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.error,
                    contentColor = colors.onError
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(Res.string.team_reset_confirm_action))
            }
        }
    )
}

@PreviewLightDark
@Composable
private fun ResetPasswordConfirmDialogPreview() {
    JustDoneItTheme {
        Surface {
            ResetPasswordConfirmDialog(
                targetUser = previewTeamMember,
                onConfirm = {},
                onDismiss = {}
            )
        }
    }
}
