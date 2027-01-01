/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_password_hide_description
import justdoneit.shared.generated.resources.common_password_show_description
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun PasswordTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    enabled: Boolean,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    visibilityToggleTestTag: String? = null
) {
    // Use plain remember (NOT rememberTextFieldState/rememberSaveable) so plaintext passwords
    // are never serialized into Android's onSaveInstanceState Bundle.
    val textFieldState = remember { TextFieldState(initialText = value) }
    var lastEmittedValue by remember { mutableStateOf(value) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (value != lastEmittedValue && textFieldState.text.toString() != value) {
            lastEmittedValue = value
            if (value.isEmpty()) {
                textFieldState.clearText()
                textFieldState.undoState.clearHistory()
            } else {
                textFieldState.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { typed ->
                if (typed != lastEmittedValue) {
                    lastEmittedValue = typed
                    currentOnValueChange(typed)
                }
            }
    }

    DisposableEffect(textFieldState) {
        onDispose {
            textFieldState.clearText()
            textFieldState.undoState.clearHistory()
        }
    }

    OutlinedSecureTextField(
        state = textFieldState,
        label = { Text(label) },
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        textObfuscationMode = if (visible) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.Hidden
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = imeAction
        ),
        onKeyboardAction = { performDefaultAction ->
            val currentText = textFieldState.text.toString()
            if (currentText != lastEmittedValue) {
                lastEmittedValue = currentText
                currentOnValueChange(currentText)
            }
            if (imeAction == ImeAction.Done) {
                onImeAction()
            } else {
                onImeAction()
                performDefaultAction()
            }
        },
        trailingIcon = {
            IconToggleButton(
                checked = visible,
                onCheckedChange = { onToggleVisibility() },
                enabled = enabled,
                modifier = if (visibilityToggleTestTag != null) {
                    Modifier.testTag(visibilityToggleTestTag)
                } else {
                    Modifier
                }
            ) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (visible) {
                            Res.string.common_password_hide_description
                        } else {
                            Res.string.common_password_show_description
                        }
                    )
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

@PreviewLightDark
@Composable
private fun PasswordTextFieldPreview() {
    JustDoneItTheme {
        Surface {
            PasswordTextField(
                value = "••••••••••",
                onValueChange = {},
                label = "Hasło",
                visible = false,
                onToggleVisibility = {},
                enabled = true,
                onImeAction = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
