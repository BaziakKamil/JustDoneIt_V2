/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.ui.screens.auth.LoginScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.SuperAdminWebOnlyScreen
import pl.kamilbaziak.justdoneit.ui.screens.projects.ProjectsListScreen
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginUiState

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = Application::class,
    qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi"
)
class VisualRegressionScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loginScreenLight() = captureScreen(
        fileName = "login_light.png",
        darkTheme = false
    ) { LoginContent() }

    @Test
    fun loginScreenDark() = captureScreen(
        fileName = "login_dark.png",
        darkTheme = true
    ) { LoginContent() }

    @Test
    fun loginScreenLargeFont() = captureScreen(
        fileName = "login_light_font130.png",
        darkTheme = false,
        fontScale = 1.3f
    ) { LoginContent() }

    @Test
    @Config(qualifiers = "pl-rPL-w360dp-h740dp-xxhdpi")
    fun loginScreenCompact360dp() = captureScreen(
        fileName = "login_light_w360dp.png",
        darkTheme = false
    ) { LoginContent() }

    @Test
    fun projectsListScreenLight() = captureScreen(
        fileName = "projects_list_light.png",
        darkTheme = false
    ) { ProjectsListContent() }

    @Test
    fun projectsListScreenDark() = captureScreen(
        fileName = "projects_list_dark.png",
        darkTheme = true
    ) { ProjectsListContent() }

    @Test
    @Config(qualifiers = "pl-rPL-w360dp-h740dp-xxhdpi")
    fun projectsListScreenCompact360dp() = captureScreen(
        fileName = "projects_list_light_w360dp.png",
        darkTheme = false
    ) { ProjectsListContent() }

    @Test
    fun projectDetailInProgressLight() = captureScreen(
        fileName = "project_detail_in_progress_light.png",
        darkTheme = false
    ) { ProjectDetailContent(active = true) }

    @Test
    fun projectDetailInProgressDark() = captureScreen(
        fileName = "project_detail_in_progress_dark.png",
        darkTheme = true
    ) { ProjectDetailContent(active = true) }

    @Test
    fun projectDetailInProgressLargeFont() = captureScreen(
        fileName = "project_detail_in_progress_light_font130.png",
        darkTheme = false,
        fontScale = 1.3f
    ) { ProjectDetailContent(active = true) }

    @Test
    @Config(qualifiers = "pl-rPL-w360dp-h740dp-xxhdpi")
    fun projectDetailInProgressCompact360dp() = captureScreen(
        fileName = "project_detail_in_progress_light_w360dp.png",
        darkTheme = false
    ) { ProjectDetailContent(active = true) }

    @Test
    fun projectDetailClosedLight() = captureScreen(
        fileName = "project_detail_closed_light.png",
        darkTheme = false
    ) { ProjectDetailContent(active = false) }

    @Test
    fun projectDetailClosedDark() = captureScreen(
        fileName = "project_detail_closed_dark.png",
        darkTheme = true
    ) { ProjectDetailContent(active = false) }

    @Test
    fun superAdminWebOnlyLight() = captureScreen(
        fileName = "super_admin_web_only_light.png",
        darkTheme = false
    ) { SuperAdminContent() }

    @Test
    fun superAdminWebOnlyDark() = captureScreen(
        fileName = "super_admin_web_only_dark.png",
        darkTheme = true
    ) { SuperAdminContent() }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun captureScreen(
        fileName: String,
        darkTheme: Boolean,
        fontScale: Float = 1.0f,
        content: @Composable () -> Unit
    ) {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = fontScale
                )
            ) {
                JustDoneItTheme(darkTheme = darkTheme) {
                    Surface {
                        content()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage(
            filePath = "${roborazziSystemPropertyOutputDirectory()}/$fileName"
        )
    }

    @Composable
    private fun LoginContent() {
        LoginScreen(
            uiState = LoginUiState(companySlug = "justdoneit", username = "k.baziak"),
            snackbarHostState = remember { SnackbarHostState() },
            onCompanySlugChanged = {},
            onUsernameChanged = {},
            onPasswordChanged = {},
            onTogglePasswordVisibility = {},
            onSubmit = {},
            onForgotPasswordClick = {}
        )
    }

    @Composable
    private fun ProjectsListContent() {
        ProjectsListScreen(
            uiState = ProjectsListUiState(
                items = listOf(
                    UiTestFixtures.activeProjectSummary,
                    UiTestFixtures.poolProjectSummary
                )
            ),
            showViewFilters = true,
            isPoolMode = false,
            onViewSelected = {},
            onSearchQueryChanged = {},
            onSearchSubmit = {},
            onRefresh = {},
            onLoadNextPage = {},
            onProjectClick = {},
            onClaimProject = {}
        )
    }

    @Composable
    private fun ProjectDetailContent(active: Boolean) {
        RenderProjectDetailForTest(
            uiState = if (active) {
                UiTestFixtures.activeProjectDetailUiState
            } else {
                UiTestFixtures.closedProjectDetailUiState
            }
        )
    }

    @Composable
    private fun SuperAdminContent() {
        SuperAdminWebOnlyScreen(
            user = UiTestFixtures.superAdminUser,
            onLogoutClick = {}
        )
    }
}
