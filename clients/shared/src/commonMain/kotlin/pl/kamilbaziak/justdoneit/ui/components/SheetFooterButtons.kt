/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_cancel
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun SheetFooterButtons(
    submitLabel: String,
    isSubmitting: Boolean,
    submitEnabled: Boolean = !isSubmitting,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    submitButtonTestTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onDismiss,
            enabled = !isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = stringResource(Res.string.common_cancel),
                style = MaterialTheme.typography.labelLarge
            )
        }
        Button(
            onClick = onSubmit,
            enabled = submitEnabled && !isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .let { base -> if (submitButtonTestTag != null) base.testTag(submitButtonTestTag) else base }
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = submitLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SheetFooterButtonsPreview() {
    JustDoneItTheme {
        Surface {
            SheetFooterButtons(
                submitLabel = "Zapisz",
                isSubmitting = false,
                onDismiss = {},
                onSubmit = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
