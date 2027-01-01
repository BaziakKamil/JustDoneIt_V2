/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.screens.auth.LoginScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.SuperAdminWebOnlyScreen
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.ReportMaterialSheet
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailTab
import pl.kamilbaziak.justdoneit.ui.screens.projects.ProjectsListScreen
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginUiState
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [35],
    application = Application::class,
    qualifiers = "pl-rPL-w411dp-h891dp-xxhdpi"
)
class ComposeUiInteractionsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loginScreenAcceptsCredentialsTogglesPasswordVisibilitySubmitsAndShowsError() {
        var submitted = false
        var toggledVisibility = 0

        composeTestRule.setContent {
            var state by remember {
                mutableStateOf(
                    LoginUiState(
                        errorMessage = UiText.DynamicText("Nieprawidłowe dane logowania.")
                    )
                )
            }
            JustDoneItTheme(darkTheme = false) {
                LoginScreen(
                    uiState = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onCompanySlugChanged = { state = state.copy(companySlug = it) },
                    onUsernameChanged = { state = state.copy(username = it) },
                    onPasswordChanged = { state = state.copy(password = it) },
                    onTogglePasswordVisibility = {
                        toggledVisibility += 1
                        state = state.copy(isPasswordVisible = !state.isPasswordVisible)
                    },
                    onSubmit = { submitted = true },
                    onForgotPasswordClick = {}
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_ERROR_BANNER).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_COMPANY_SLUG_FIELD).performTextInput("justdoneit")
        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_USERNAME_FIELD).performTextInput("k.baziak")
        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_PASSWORD_FIELD).performTextInput("asdf123!@#")
        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_PASSWORD_VISIBILITY_TOGGLE).performClick()
        composeTestRule.onNodeWithTag(UiTestTags.LOGIN_SUBMIT_BUTTON).performClick()

        assertEquals(1, toggledVisibility)
        assertTrue(submitted)
    }

    @Test
    fun projectsListScreenSwitchesFiltersAndTriggersClaimFromPool() {
        var selectedView = ProjectView.ACTIVE
        var claimedProjectId: String? = null

        composeTestRule.setContent {
            var currentView by remember { mutableStateOf(ProjectView.ACTIVE) }
            JustDoneItTheme(darkTheme = false) {
                ProjectsListScreen(
                    uiState = ProjectsListUiState(
                        selectedView = currentView,
                        items = if (currentView == ProjectView.POOL) {
                            listOf(UiTestFixtures.poolProjectSummary)
                        } else {
                            listOf(UiTestFixtures.activeProjectSummary)
                        }
                    ),
                    showViewFilters = true,
                    isPoolMode = currentView == ProjectView.POOL,
                    onViewSelected = {
                        currentView = it
                        selectedView = it
                    },
                    onSearchQueryChanged = {},
                    onSearchSubmit = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onProjectClick = {},
                    onClaimProject = { claimedProjectId = it.id }
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.PROJECTS_FILTER_ACTIVE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.PROJECTS_FILTER_COMPLETED).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.PROJECTS_FILTER_CLOSED).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.PROJECTS_FILTER_POOL).performClick()

        assertEquals(ProjectView.POOL, selectedView)
        composeTestRule.onNodeWithTag(UiTestTags.PROJECT_CARD_CLAIM_BUTTON).performClick()
        assertEquals(UiTestFixtures.poolProjectSummary.id, claimedProjectId)
    }

    @Test
    fun closedProjectDetailScreenIsStrictlyReadOnly() {
        composeTestRule.setContent {
            var selectedTab by remember { mutableStateOf(ProjectDetailTab.STAGE) }
            JustDoneItTheme(darkTheme = false) {
                RenderProjectDetailForTest(
                    uiState = UiTestFixtures.closedProjectDetailUiState.copy(selectedTab = selectedTab),
                    onTabSelected = { selectedTab = it }
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.CLOSED_ARCHIVE_BANNER).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.PROJECT_DETAIL_OVERFLOW_MENU).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_CLAIM).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_START).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_COMPLETE).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_CLOSE).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_REOPEN).assertDoesNotExist()

        composeTestRule.onNodeWithTag(UiTestTags.PROJECT_DETAIL_TAB_MATERIALS).performClick()
        composeTestRule.onNodeWithTag(UiTestTags.MATERIALS_REPORT_BUTTON).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.MATERIAL_ACTION_PREPARED).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.MATERIAL_ACTION_RESOLVED).assertDoesNotExist()
    }

    @Test
    fun workerPermissionsHideManagerOnlyOverflowMenuOnActiveProject() {
        composeTestRule.setContent {
            JustDoneItTheme(darkTheme = false) {
                RenderProjectDetailForTest(
                    uiState = UiTestFixtures.activeProjectDetailUiState.copy(
                        details = UiTestFixtures.activeProjectDetailUiState.details.copy(
                            permissions = UiTestFixtures.workerRestrictedPermissions
                        )
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.PROJECT_DETAIL_OVERFLOW_MENU).assertDoesNotExist()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_START).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.STAGE_ACTION_CLOSE).assertDoesNotExist()
    }

    @Test
    fun reportMaterialSheetRetryBannerPreservesDraftAndTriggersRetry() {
        var retryCalls = 0

        composeTestRule.setContent {
            JustDoneItTheme(darkTheme = false) {
                ReportMaterialSheet(
                    isVisible = true,
                    draft = UiTestFixtures.retryMaterialDraftState,
                    validationError = null,
                    onItemNameChanged = {},
                    onQuantityNoteChanged = {},
                    onSubmit = { retryCalls += 1 },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.RETRY_BANNER).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.REPORT_MATERIAL_ITEM_FIELD)
            .assertTextContains("Fuga elastyczna")
        composeTestRule.onNodeWithTag(UiTestTags.REPORT_MATERIAL_QUANTITY_FIELD)
            .assertTextContains("3 worki")
        composeTestRule.onNodeWithTag(UiTestTags.RETRY_BANNER_ACTION).performClick()

        assertEquals(1, retryCalls)
    }

    @Test
    fun superAdminWebOnlyScreenShowsGuardAndTriggersLogout() {
        var logoutClicked = false

        composeTestRule.setContent {
            JustDoneItTheme(darkTheme = false) {
                SuperAdminWebOnlyScreen(
                    user = UiTestFixtures.superAdminUser,
                    onLogoutClick = { logoutClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag(UiTestTags.SUPER_ADMIN_WEB_ONLY_SCREEN).assertIsDisplayed()
        composeTestRule.onNodeWithTag(UiTestTags.SUPER_ADMIN_LOGOUT_BUTTON).performClick()

        assertTrue(logoutClicked)
    }
}
