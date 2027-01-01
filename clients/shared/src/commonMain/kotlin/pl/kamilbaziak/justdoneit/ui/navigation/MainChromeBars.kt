/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_back
import justdoneit.shared.generated.resources.nav_action_create_project
import justdoneit.shared.generated.resources.nav_action_create_user
import justdoneit.shared.generated.resources.nav_action_open_profile
import justdoneit.shared.generated.resources.nav_tab_notifications
import justdoneit.shared.generated.resources.nav_tab_pool
import justdoneit.shared.generated.resources.nav_tab_profile
import justdoneit.shared.generated.resources.nav_tab_projects
import justdoneit.shared.generated.resources.nav_tab_team
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveTopBarCreateAction
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

private const val MAX_BADGE_COUNT = 99L

internal fun bottomTabsForRole(isManager: Boolean): List<BottomNavTab> = if (isManager) {
    listOf(
        BottomNavTab(MainRoute.Projects, Res.string.nav_tab_projects, Icons.AutoMirrored.Rounded.Assignment),
        BottomNavTab(MainRoute.Pool, Res.string.nav_tab_pool, Icons.Rounded.Workspaces),
        BottomNavTab(MainRoute.Notifications, Res.string.nav_tab_notifications, Icons.Rounded.Notifications),
        BottomNavTab(MainRoute.Team, Res.string.nav_tab_team, Icons.Rounded.Group)
    )
} else {
    listOf(
        BottomNavTab(MainRoute.Projects, Res.string.nav_tab_projects, Icons.AutoMirrored.Rounded.Assignment),
        BottomNavTab(MainRoute.Pool, Res.string.nav_tab_pool, Icons.Rounded.Workspaces),
        BottomNavTab(MainRoute.Notifications, Res.string.nav_tab_notifications, Icons.Rounded.Notifications),
        BottomNavTab(MainRoute.Profile, Res.string.nav_tab_profile, Icons.Rounded.Person)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainTopAppBar(
    title: String,
    userRole: UserRole,
    showBackArrow: Boolean,
    showCreateProject: Boolean,
    showCreateUser: Boolean,
    showProfileAction: Boolean,
    onBackClick: () -> Unit,
    onCreateProjectClick: () -> Unit,
    onCreateUserClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val hasTrailingAction = showProfileAction || showCreateProject || showCreateUser

    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
        },
        navigationIcon = {
            if (showBackArrow) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(Res.string.common_back)
                    )
                }
            }
        },
        actions = {
            RoleBadge(
                role = userRole,
                modifier = Modifier.padding(end = if (hasTrailingAction) 4.dp else 16.dp)
            )
            if (showCreateProject) {
                AdaptiveTopBarCreateAction(
                    contentDescription = stringResource(Res.string.nav_action_create_project),
                    onClick = onCreateProjectClick,
                    modifier = Modifier.testTag(UiTestTags.TOP_BAR_CREATE_PROJECT_ACTION)
                )
            }
            if (showCreateUser) {
                AdaptiveTopBarCreateAction(
                    contentDescription = stringResource(Res.string.nav_action_create_user),
                    onClick = onCreateUserClick,
                    modifier = Modifier.testTag(UiTestTags.TOP_BAR_CREATE_USER_ACTION)
                )
            }
            if (showProfileAction) {
                IconButton(
                    onClick = onProfileClick,
                    modifier = Modifier.testTag(UiTestTags.TOP_BAR_PROFILE_ACTION)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = stringResource(Res.string.nav_action_open_profile)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.background,
            titleContentColor = colors.onBackground
        )
    )
}

@Composable
internal fun MainBottomNavigationBar(
    tabs: List<BottomNavTab>,
    selectedRoute: MainRoute?,
    poolCount: Long,
    unreadNotificationsCount: Long,
    onTabSelected: (MainRoute) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val extendedColors = JustDoneItTheme.extendedColors

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.outlineVariant)
        NavigationBar(
            containerColor = colors.surface,
            tonalElevation = 0.dp
        ) {
            tabs.forEach { tab ->
                val selected = tab.route == selectedRoute
                val tabTag = when (tab.route) {
                    MainRoute.Projects -> UiTestTags.NAV_TAB_PROJECTS
                    MainRoute.Pool -> UiTestTags.NAV_TAB_POOL
                    MainRoute.Notifications -> UiTestTags.NAV_TAB_NOTIFICATIONS
                    MainRoute.Team -> UiTestTags.NAV_TAB_TEAM
                    MainRoute.Profile -> UiTestTags.NAV_TAB_PROFILE
                    else -> null
                }
                NavigationBarItem(
                    selected = selected,
                    onClick = { onTabSelected(tab.route) },
                    modifier = if (tabTag != null) Modifier.testTag(tabTag) else Modifier,
                    icon = {
                        when (tab.route) {
                            MainRoute.Pool -> BadgedBox(
                                badge = {
                                    if (poolCount > 0L) {
                                        Badge(
                                            containerColor = colors.secondary,
                                            contentColor = colors.onSecondary
                                        ) {
                                            Text(
                                                text = formatBadgeCount(poolCount),
                                                style = MaterialTheme.typography.labelSmall.tabular()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(imageVector = tab.icon, contentDescription = null)
                            }

                            MainRoute.Notifications -> BadgedBox(
                                badge = {
                                    if (unreadNotificationsCount > 0L) {
                                        Badge(
                                            containerColor = extendedColors.accentMuted,
                                            contentColor = colors.onPrimary
                                        ) {
                                            Text(
                                                text = formatBadgeCount(unreadNotificationsCount),
                                                style = MaterialTheme.typography.labelSmall.tabular()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(imageVector = tab.icon, contentDescription = null)
                            }

                            else -> Icon(imageVector = tab.icon, contentDescription = null)
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(tab.labelResource),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryContainer,
                        selectedTextColor = colors.onBackground,
                        indicatorColor = colors.primaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant
                    )
                )
            }
        }
    }
}

internal fun formatBadgeCount(count: Long): String =
    if (count > MAX_BADGE_COUNT) "${MAX_BADGE_COUNT}+" else count.toString()

@PreviewLightDark
@Composable
private fun MainChromeBarsPreview() {
    JustDoneItTheme {
        Surface {
            Column {
                MainTopAppBar(
                    title = "Projekty",
                    userRole = UserRole.ADMIN,
                    showBackArrow = false,
                    showCreateProject = true,
                    showCreateUser = false,
                    showProfileAction = true,
                    onBackClick = {},
                    onCreateProjectClick = {},
                    onCreateUserClick = {},
                    onProfileClick = {}
                )
                MainBottomNavigationBar(
                    tabs = bottomTabsForRole(isManager = true),
                    selectedRoute = MainRoute.Projects,
                    poolCount = 2L,
                    unreadNotificationsCount = 4L,
                    onTabSelected = {}
                )
            }
        }
    }
}
