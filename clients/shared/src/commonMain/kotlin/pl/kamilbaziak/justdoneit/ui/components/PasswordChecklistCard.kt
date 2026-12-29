/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.password_checklist_differs_current
import justdoneit.shared.generated.resources.password_checklist_matches_confirm
import justdoneit.shared.generated.resources.password_checklist_max_bytes
import justdoneit.shared.generated.resources.password_checklist_min_length
import justdoneit.shared.generated.resources.password_checklist_satisfied_description
import justdoneit.shared.generated.resources.password_checklist_title
import justdoneit.shared.generated.resources.password_checklist_unsatisfied_description
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.PasswordChecklistState
import pl.kamilbaziak.justdoneit.ui.common.PasswordPolicyLimits
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.password_checklist_title),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            ChecklistItem(
                label = stringResource(
                    Res.string.password_checklist_min_length,
                    PasswordPolicyLimits.MIN_LENGTH
                ),
                satisfied = checklist.hasMinLength
            )
            ChecklistItem(
                label = stringResource(
                    Res.string.password_checklist_max_bytes,
                    PasswordPolicyLimits.MAX_UTF8_BYTES
                ),
                satisfied = checklist.withinMaxUtf8Bytes
            )
            if (checklist.differsFromCurrent != null) {
                ChecklistItem(
                    label = stringResource(Res.string.password_checklist_differs_current),
                    satisfied = checklist.differsFromCurrent
                )
            }
            ChecklistItem(
                label = stringResource(Res.string.password_checklist_matches_confirm),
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
            contentDescription = stringResource(
                if (satisfied) {
                    Res.string.password_checklist_satisfied_description
                } else {
                    Res.string.password_checklist_unsatisfied_description
                }
            ),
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

@PreviewLightDark
@Composable
private fun PasswordChecklistCardPreview() {
    JustDoneItTheme {
        Surface {
            PasswordChecklistCard(
                checklist = PasswordChecklistState(
                    hasMinLength = true,
                    withinMaxUtf8Bytes = true,
                    differsFromCurrent = true,
                    matchesConfirmation = false
                ),
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
