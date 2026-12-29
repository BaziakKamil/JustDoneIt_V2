/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.role_admin
import justdoneit.shared.generated.resources.role_super_admin
import justdoneit.shared.generated.resources.role_supervisor
import justdoneit.shared.generated.resources.role_worker
import justdoneit.shared.generated.resources.theme_mode_dark
import justdoneit.shared.generated.resources.theme_mode_light
import justdoneit.shared.generated.resources.theme_mode_system
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import pl.kamilbaziak.justdoneit.AppCopyrightNotice
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.labelResource
import pl.kamilbaziak.justdoneit.ui.common.userInitials
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode

class NavigationAndLabelsTest {

    @Test
    fun bottomTabsForRoleShowsTeamForManagersAndProfileForWorkers() {
        val managerRoutes = bottomTabsForRole(isManager = true).map { it.route }
        assertEquals(
            listOf(MainRoute.Projects, MainRoute.Pool, MainRoute.Notifications, MainRoute.Team),
            managerRoutes
        )

        val workerRoutes = bottomTabsForRole(isManager = false).map { it.route }
        assertEquals(
            listOf(MainRoute.Projects, MainRoute.Pool, MainRoute.Notifications, MainRoute.Profile),
            workerRoutes
        )
    }

    @Test
    fun formatBadgeCountCapsValuesAbove99() {
        assertEquals("0", formatBadgeCount(0L))
        assertEquals("1", formatBadgeCount(1L))
        assertEquals("99", formatBadgeCount(99L))
        assertEquals("99+", formatBadgeCount(100L))
        assertEquals("99+", formatBadgeCount(1200L))
    }

    @Test
    fun userInitialsHandlesBlankSingleMultiWordAndLowercaseNames() {
        assertEquals("?", userInitials(""))
        assertEquals("?", userInitials("   \t  "))
        assertEquals("JA", userInitials("jan"))
        assertEquals("KB", userInitials("Kamil Baziak"))
        assertEquals("JK", userInitials("  jan   adam   kowalski  "))
    }

    @Test
    fun roleAndThemeLabelResourcesMapEveryEnumValue() {
        assertEquals(Res.string.role_super_admin, UserRole.SUPER_ADMIN.labelResource())
        assertEquals(Res.string.role_admin, UserRole.ADMIN.labelResource())
        assertEquals(Res.string.role_supervisor, UserRole.SUPERVISOR.labelResource())
        assertEquals(Res.string.role_worker, UserRole.WORKER.labelResource())
        assertEquals(
            listOf(UserRole.ADMIN, UserRole.SUPERVISOR, UserRole.WORKER),
            UserRole.COMPANY_ROLES
        )

        assertEquals(Res.string.theme_mode_system, ThemeMode.SYSTEM.labelResource())
        assertEquals(Res.string.theme_mode_light, ThemeMode.LIGHT.labelResource())
        assertEquals(Res.string.theme_mode_dark, ThemeMode.DARK.labelResource())
    }

    @Test
    fun appCopyrightNoticeContainsAuthorAndCopyrightStatement() {
        assertTrue(AppCopyrightNotice.AUTHOR.contains("Kamil Baziak"))
        assertTrue(AppCopyrightNotice.NOTICE.contains("Copyright"))
        assertTrue(AppCopyrightNotice.NOTICE.contains("Kamil Baziak"))
    }
}
