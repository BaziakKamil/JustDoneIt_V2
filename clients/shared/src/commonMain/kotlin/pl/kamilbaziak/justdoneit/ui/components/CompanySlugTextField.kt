/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.login_company_slug_label
import justdoneit.shared.generated.resources.login_company_slug_placeholder
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

private const val MAX_COMPANY_SLUG_LENGTH = 64

@Composable
fun CompanySlugTextField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { updated ->
            if (updated.length <= MAX_COMPANY_SLUG_LENGTH) {
                onValueChange(updated)
            }
        },
        label = { Text(stringResource(Res.string.login_company_slug_label)) },
        placeholder = { Text(stringResource(Res.string.login_company_slug_placeholder)) },
        singleLine = true,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next
        ),
        keyboardActions = KeyboardActions(
            onNext = { onNext() }
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@PreviewLightDark
@Composable
private fun CompanySlugTextFieldPreview() {
    JustDoneItTheme {
        Surface {
            CompanySlugTextField(
                value = "justdoneit",
                onValueChange = {},
                enabled = true,
                onNext = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
