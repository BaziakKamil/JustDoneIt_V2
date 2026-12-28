package pl.kamilbaziak.justdoneit.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

object PasswordPolicyLimits {
    const val MIN_LENGTH = 10
    const val MAX_UTF8_BYTES = 72
    const val RESET_CODE_LENGTH = 8
}

@Immutable
data class PasswordChecklistState(
    val hasMinLength: Boolean,
    val withinMaxUtf8Bytes: Boolean,
    val differsFromCurrent: Boolean?,
    val matchesConfirmation: Boolean
) {
    val isValid: Boolean
        get() = hasMinLength &&
            withinMaxUtf8Bytes &&
            (differsFromCurrent ?: true) &&
            matchesConfirmation
}

fun evaluatePassword(
    newPassword: String,
    confirmation: String,
    currentPassword: String? = null
): PasswordChecklistState {
    val nonBlank = newPassword.isNotBlank()
    val byteCount = newPassword.encodeToByteArray().size
    val differs = currentPassword?.let { current ->
        nonBlank && newPassword != current
    }
    return PasswordChecklistState(
        hasMinLength = nonBlank && newPassword.length >= PasswordPolicyLimits.MIN_LENGTH,
        withinMaxUtf8Bytes = nonBlank && byteCount <= PasswordPolicyLimits.MAX_UTF8_BYTES,
        differsFromCurrent = differs,
        matchesConfirmation = nonBlank && newPassword == confirmation
    )
}

/**
 * Normalizes a reset code strictly to ASCII uppercase alphanumeric characters (`0-9`, `A-Z`)
 * without locale-dependent or Unicode case-folding surprises (e.g. `ß -> SS`), truncated to
 * the 8-character Base31 code length.
 */
fun normalizeResetCodeInput(raw: String): String = buildString(PasswordPolicyLimits.RESET_CODE_LENGTH) {
    for (ch in raw) {
        val upper = if (ch in 'a'..'z') ch - ('a' - 'A') else ch
        if (upper in 'A'..'Z' || upper in '0'..'9') {
            append(upper)
            if (length == PasswordPolicyLimits.RESET_CODE_LENGTH) break
        }
    }
}

/**
 * Formats an 8-character reset code visually as `XXXX-XXXX` while preserving partial typing.
 */
fun formatResetCodeDisplay(normalized: String): String {
    val clean = normalizeResetCodeInput(normalized)
    return if (clean.length > 4) {
        "${clean.substring(0, 4)}-${clean.substring(4)}"
    } else {
        clean
    }
}

@Composable
fun PasswordChecklistCard(
    checklist: PasswordChecklistState,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Wymagania dla nowego hasła",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            ChecklistItem(
                label = "Co najmniej ${PasswordPolicyLimits.MIN_LENGTH} znaków (nie same spacje)",
                satisfied = checklist.hasMinLength
            )
            ChecklistItem(
                label = "Maksymalnie ${PasswordPolicyLimits.MAX_UTF8_BYTES} bajtów UTF-8",
                satisfied = checklist.withinMaxUtf8Bytes
            )
            if (checklist.differsFromCurrent != null) {
                ChecklistItem(
                    label = "Różne od aktualnego hasła",
                    satisfied = checklist.differsFromCurrent
                )
            }
            ChecklistItem(
                label = "Powtórzone hasło jest identyczne",
                satisfied = checklist.matchesConfirmation
            )
        }
    }
}

@Composable
private fun ChecklistItem(
    label: String,
    satisfied: Boolean
) {
    val extendedColors = JustDoneItTheme.extendedColors
    val colors = MaterialTheme.colorScheme
    val tint = if (satisfied) extendedColors.statusCompleted.content else colors.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (satisfied) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (satisfied) "Spełnione" else "Niespełnione",
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (satisfied) colors.onSurface else colors.onSurfaceVariant
        )
    }
}
