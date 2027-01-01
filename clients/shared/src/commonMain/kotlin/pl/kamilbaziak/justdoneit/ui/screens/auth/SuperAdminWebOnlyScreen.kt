/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.super_admin_web_only_icon_description
import justdoneit.shared.generated.resources.super_admin_web_only_logout
import justdoneit.shared.generated.resources.super_admin_web_only_message
import justdoneit.shared.generated.resources.super_admin_web_only_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun SuperAdminWebOnlyScreen(
    user: UserProfile,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(UiTestTags.SUPER_ADMIN_WEB_ONLY_SCREEN),
        containerColor = colors.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = stringResource(Res.string.super_admin_web_only_icon_description),
                        tint = colors.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(Res.string.super_admin_web_only_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(Res.string.super_admin_web_only_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface
                    )
                    RoleBadge(role = user.role)
                    Button(
                        onClick = onLogoutClick,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .heightIn(min = 48.dp)
                            .testTag(UiTestTags.SUPER_ADMIN_LOGOUT_BUTTON)
                    ) {
                        Text(
                            text = stringResource(Res.string.super_admin_web_only_logout),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SuperAdminWebOnlyScreenPreview() {
    JustDoneItTheme {
        SuperAdminWebOnlyScreen(
            user = UserProfile(
                id = "super-admin-preview",
                username = "superadmin",
                fullName = "Platform Admin",
                specialization = "platform",
                role = UserRole.SUPER_ADMIN,
                mustChangePassword = false,
                isActive = true
            ),
            onLogoutClick = {}
        )
    }
}
