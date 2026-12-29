/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.team_action_activate
import justdoneit.shared.generated.resources.team_action_deactivate
import justdoneit.shared.generated.resources.team_action_edit
import justdoneit.shared.generated.resources.team_action_reset_password
import justdoneit.shared.generated.resources.team_member_self_suffix
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.userInitials
import pl.kamilbaziak.justdoneit.ui.components.ActiveStatusPill
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeamMemberCard(
    user: UserProfile,
    isSelf: Boolean,
    canManage: Boolean,
    isMutating: Boolean,
    onEditClick: () -> Unit,
    onResetPasswordClick: () -> Unit,
    onToggleActiveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = userInitials(user.fullName),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onPrimaryContainer
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isSelf) {
                            stringResource(Res.string.team_member_self_suffix, user.fullName)
                        } else {
                            user.fullName
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoleBadge(role = user.role)
                if (canManage) {
                    ActiveStatusPill(isActive = user.isActive)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (user.specialization.isNotBlank()) {
                    MemberInfoLine(
                        icon = Icons.Rounded.Build,
                        text = user.specialization
                    )
                }
                user.email?.takeIf { it.isNotBlank() }?.let { email ->
                    MemberInfoLine(
                        icon = Icons.Rounded.AlternateEmail,
                        text = email
                    )
                }
                user.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                    MemberInfoLine(
                        icon = Icons.Rounded.Phone,
                        text = phone,
                        tabular = true
                    )
                }
            }

            if (canManage) {
                HorizontalDivider(color = colors.outlineVariant)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = onEditClick,
                        enabled = !isMutating,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(Res.string.team_action_edit),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    TextButton(
                        onClick = onResetPasswordClick,
                        enabled = !isMutating && user.isActive,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockReset,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(Res.string.team_action_reset_password),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (!isSelf) {
                        TextButton(
                            onClick = onToggleActiveClick,
                            enabled = !isMutating,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = if (user.isActive) {
                                    Icons.Rounded.PersonOff
                                } else {
                                    Icons.Rounded.PersonOutline
                                },
                                contentDescription = null,
                                tint = if (user.isActive) colors.error else colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (user.isActive) {
                                        Res.string.team_action_deactivate
                                    } else {
                                        Res.string.team_action_activate
                                    }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (user.isActive) colors.error else colors.primary,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberInfoLine(
    icon: ImageVector,
    text: String,
    tabular: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = if (tabular) {
                MaterialTheme.typography.bodyMedium.tabular()
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = colors.onSurfaceVariant
        )
    }
}

internal val previewTeamMember = UserProfile(
    id = "user-worker-1",
    username = "t.nowak",
    fullName = "Tomasz Nowak",
    email = "tomasz@justdoneit.pl",
    phone = "+48602300400",
    specialization = "glazurnik",
    role = UserRole.WORKER,
    isActive = true,
    mustChangePassword = false
)

@PreviewLightDark
@Composable
private fun TeamMemberCardPreview() {
    JustDoneItTheme {
        Surface {
            TeamMemberCard(
                user = previewTeamMember,
                isSelf = false,
                canManage = true,
                isMutating = false,
                onEditClick = {},
                onResetPasswordClick = {},
                onToggleActiveClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
