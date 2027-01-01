/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_not_provided
import justdoneit.shared.generated.resources.profile_action_change_password
import justdoneit.shared.generated.resources.profile_action_logout
import justdoneit.shared.generated.resources.profile_action_refresh
import justdoneit.shared.generated.resources.profile_label_company
import justdoneit.shared.generated.resources.profile_label_email
import justdoneit.shared.generated.resources.profile_label_phone
import justdoneit.shared.generated.resources.profile_label_specialization
import justdoneit.shared.generated.resources.profile_label_username
import justdoneit.shared.generated.resources.profile_section_account
import justdoneit.shared.generated.resources.profile_section_appearance
import justdoneit.shared.generated.resources.profile_section_security
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.labelResource
import pl.kamilbaziak.justdoneit.ui.common.userInitials
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun ProfileScreen(
    user: UserProfile,
    themeMode: ThemeMode,
    isRefreshing: Boolean,
    errorMessage: String?,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onChangePasswordClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val notProvided = stringResource(Res.string.common_not_provided)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (errorMessage != null) {
            InlineErrorBanner(message = errorMessage)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = userInitials(user.fullName),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimaryContainer
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = user.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                    RoleBadge(role = user.role)
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.profile_section_account),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                )
                val companyLabel = formatCompanyLabel(user.companyName, user.companySlug)
                if (companyLabel != null) {
                    ProfileDetailRow(
                        icon = Icons.Rounded.Business,
                        label = stringResource(Res.string.profile_label_company),
                        value = companyLabel
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 52.dp),
                        color = colors.outlineVariant
                    )
                }
                ProfileDetailRow(
                    icon = Icons.Rounded.Badge,
                    label = stringResource(Res.string.profile_label_username),
                    value = "@${user.username}"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = colors.outlineVariant
                )
                ProfileDetailRow(
                    icon = Icons.Rounded.Build,
                    label = stringResource(Res.string.profile_label_specialization),
                    value = user.specialization.ifBlank { notProvided }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = colors.outlineVariant
                )
                ProfileDetailRow(
                    icon = Icons.Rounded.AlternateEmail,
                    label = stringResource(Res.string.profile_label_email),
                    value = user.email?.takeIf { it.isNotBlank() } ?: notProvided
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    color = colors.outlineVariant
                )
                ProfileDetailRow(
                    icon = Icons.Rounded.Phone,
                    label = stringResource(Res.string.profile_label_phone),
                    value = user.phone?.takeIf { it.isNotBlank() } ?: notProvided,
                    tabular = true
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(Res.string.profile_section_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeSelected(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeMode.entries.size
                            ),
                            label = {
                                Text(
                                    text = stringResource(mode.labelResource()),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(Res.string.profile_section_security),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                OutlinedButton(
                    onClick = onChangePasswordClick,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockReset,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.profile_action_change_password),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                OutlinedButton(
                    onClick = onRefreshClick,
                    enabled = !isRefreshing,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(Res.string.profile_action_refresh),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                OutlinedButton(
                    onClick = onLogoutClick,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, colors.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(UiTestTags.PROFILE_LOGOUT_BUTTON)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.profile_action_logout),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    tabular: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Text(
                text = value,
                style = if (tabular) {
                    MaterialTheme.typography.bodyLarge.tabular()
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = colors.onSurface
            )
        }
    }
}

private fun formatCompanyLabel(companyName: String?, companySlug: String?): String? {
    val cleanName = companyName?.trim()?.takeIf { it.isNotEmpty() }
    val cleanSlug = companySlug?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        cleanName != null && cleanSlug != null -> "$cleanName ($cleanSlug)"
        cleanName != null -> cleanName
        cleanSlug != null -> cleanSlug
        else -> null
    }
}

private val previewProfileUser = UserProfile(
    id = "user-admin",
    username = "k.baziak",
    fullName = "Kamil Baziak",
    email = "kamil@justdoneit.pl",
    phone = "+48601200100",
    specialization = "admin",
    role = UserRole.ADMIN,
    isActive = true,
    mustChangePassword = false,
    companyId = "company-jdi",
    companySlug = "justdoneit",
    companyName = "JustDoneIt"
)

@PreviewLightDark
@Composable
private fun ProfileScreenPreview() {
    JustDoneItTheme {
        Surface {
            ProfileScreen(
                user = previewProfileUser,
                themeMode = ThemeMode.SYSTEM,
                isRefreshing = false,
                errorMessage = null,
                onThemeModeSelected = {},
                onChangePasswordClick = {},
                onRefreshClick = {},
                onLogoutClick = {}
            )
        }
    }
}
