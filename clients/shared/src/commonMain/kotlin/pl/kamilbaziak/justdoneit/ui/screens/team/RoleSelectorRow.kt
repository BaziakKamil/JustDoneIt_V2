/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.create_user_role_label
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.labelResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoleSelectorRow(
    selectedRole: UserRole,
    enabled: Boolean,
    onRoleSelected: (UserRole) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.create_user_role_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UserRole.COMPANY_ROLES.forEach { role ->
                FilterChip(
                    selected = selectedRole == role,
                    onClick = { onRoleSelected(role) },
                    enabled = enabled,
                    shape = MaterialTheme.shapes.small,
                    label = {
                        Text(
                            text = stringResource(role.labelResource()),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun RoleSelectorRowPreview() {
    JustDoneItTheme {
        Surface {
            RoleSelectorRow(
                selectedRole = UserRole.WORKER,
                enabled = true,
                onRoleSelected = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
