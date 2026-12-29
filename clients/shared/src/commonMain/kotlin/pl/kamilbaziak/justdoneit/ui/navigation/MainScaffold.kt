/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.auth_password_changed_snackbar
import justdoneit.shared.generated.resources.nav_title_change_password
import justdoneit.shared.generated.resources.nav_title_notifications
import justdoneit.shared.generated.resources.nav_title_pool
import justdoneit.shared.generated.resources.nav_title_profile
import justdoneit.shared.generated.resources.nav_title_projects
import justdoneit.shared.generated.resources.nav_title_team
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveBottomSnackbarHost
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.screens.notifications.NotificationsRoute
import pl.kamilbaziak.justdoneit.ui.screens.pool.PoolRoute
import pl.kamilbaziak.justdoneit.ui.screens.profile.ChangePasswordRoute
import pl.kamilbaziak.justdoneit.ui.screens.profile.ProfileRoute
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.ProjectDetailRoute
import pl.kamilbaziak.justdoneit.ui.screens.projects.ProjectsRoute
import pl.kamilbaziak.justdoneit.ui.screens.team.TeamRoute
import pl.kamilbaziak.justdoneit.ui.viewmodel.NotificationsViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PoolViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectsListViewModel

@Composable
internal fun MainScaffold(
    user: UserProfile,
    shellViewModelStoreOwner: ViewModelStoreOwner
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val createProjectTrigger = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val createUserTrigger = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

    // Scoped to the authenticated shell owner so Pool & Notifications badges stay live on login
    // and cross-tab mutations refresh immediately. TeamViewModel is intentionally NOT allocated here
    // (TeamStateHolder may be injected as a singleton elsewhere, but never fetches for WORKER).
    val projectsViewModel: ProjectsListViewModel = koinViewModel(
        viewModelStoreOwner = shellViewModelStoreOwner
    )
    val poolViewModel: PoolViewModel = koinViewModel(
        viewModelStoreOwner = shellViewModelStoreOwner
    )
    val notificationsViewModel: NotificationsViewModel = koinViewModel(
        viewModelStoreOwner = shellViewModelStoreOwner
    )

    val poolState by poolViewModel.uiState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(projectsViewModel, poolViewModel, notificationsViewModel) {
        launch {
            projectsViewModel.projectCreatedEvents.collect {
                poolViewModel.refresh()
                notificationsViewModel.refresh()
            }
        }
        launch {
            projectsViewModel.projectClaimedEvents.collect {
                poolViewModel.refresh()
            }
        }
        launch {
            poolViewModel.projectClaimedEvents.collect {
                projectsViewModel.refresh()
            }
        }
    }

    val isManager = user.role == UserRole.ADMIN || user.role == UserRole.SUPERVISOR
    val isAdmin = user.role == UserRole.ADMIN
    val tabs = remember(isManager) { bottomTabsForRole(isManager) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isOnChangePassword = currentDestination?.hasRoute<MainRoute.ChangePassword>() == true
    val isOnProfile = currentDestination?.hasRoute<MainRoute.Profile>() == true
    val isOnProjects = currentDestination?.hasRoute<MainRoute.Projects>() == true
    val isOnPool = currentDestination?.hasRoute<MainRoute.Pool>() == true
    val isOnNotifications = currentDestination?.hasRoute<MainRoute.Notifications>() == true
    val isOnTeam = currentDestination?.hasRoute<MainRoute.Team>() == true
    val isOnProjectDetail = currentDestination?.hasRoute<MainRoute.ProjectDetail>() == true

    val selectedTabRoute: MainRoute? = when {
        isOnProjects -> MainRoute.Projects
        isOnPool -> MainRoute.Pool
        isOnNotifications -> MainRoute.Notifications
        isOnTeam -> MainRoute.Team
        isOnProfile -> MainRoute.Profile
        else -> null
    }

    val topBarTitle = stringResource(
        when {
            isOnChangePassword -> Res.string.nav_title_change_password
            isOnProfile -> Res.string.nav_title_profile
            isOnPool -> Res.string.nav_title_pool
            isOnNotifications -> Res.string.nav_title_notifications
            isOnTeam -> Res.string.nav_title_team
            else -> Res.string.nav_title_projects
        }
    )

    fun navigateToTab(route: MainRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openProject(projectId: String) {
        navController.navigate(MainRoute.ProjectDetail(projectId)) {
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { AdaptiveBottomSnackbarHost(snackbarHostState) },
        topBar = {
            if (!isOnProjectDetail) {
                MainTopAppBar(
                    title = topBarTitle,
                    userRole = user.role,
                    showBackArrow = isOnChangePassword || (isManager && isOnProfile),
                    showCreateProject = isOnProjects && isManager,
                    showCreateUser = isOnTeam && isAdmin,
                    showProfileAction = isManager && !isOnProfile && !isOnChangePassword,
                    onBackClick = { navController.popBackStack() },
                    onCreateProjectClick = { createProjectTrigger.tryEmit(Unit) },
                    onCreateUserClick = { createUserTrigger.tryEmit(Unit) },
                    onProfileClick = {
                        navController.navigate(MainRoute.Profile) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!isOnChangePassword && !isOnProjectDetail) {
                MainBottomNavigationBar(
                    tabs = tabs,
                    selectedRoute = selectedTabRoute,
                    poolCount = poolState.totalElements,
                    unreadNotificationsCount = notificationsState.unreadCount,
                    onTabSelected = ::navigateToTab
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MainRoute.Projects,
            modifier = if (isOnProjectDetail) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            }
        ) {
            composable<MainRoute.Projects> {
                ProjectsRoute(
                    shellViewModelStoreOwner = shellViewModelStoreOwner,
                    isManager = isManager,
                    snackbarHostState = snackbarHostState,
                    createProjectTrigger = createProjectTrigger,
                    onOpenProject = ::openProject,
                    onNavigateToPool = { navigateToTab(MainRoute.Pool) }
                )
            }

            composable<MainRoute.Pool> {
                PoolRoute(
                    shellViewModelStoreOwner = shellViewModelStoreOwner,
                    snackbarHostState = snackbarHostState,
                    onOpenProject = ::openProject
                )
            }

            composable<MainRoute.Notifications> {
                NotificationsRoute(
                    shellViewModelStoreOwner = shellViewModelStoreOwner,
                    snackbarHostState = snackbarHostState,
                    onOpenProject = ::openProject
                )
            }

            composable<MainRoute.ProjectDetail> { backStackEntry ->
                val route = backStackEntry.toRoute<MainRoute.ProjectDetail>()
                ProjectDetailRoute(
                    projectId = route.projectId,
                    onBackClick = { navController.popBackStack() },
                    onProjectMutated = {
                        projectsViewModel.refresh()
                        poolViewModel.refresh()
                        notificationsViewModel.refresh()
                    }
                )
            }

            composable<MainRoute.Team> {
                if (isManager) {
                    TeamRoute(
                        shellViewModelStoreOwner = shellViewModelStoreOwner,
                        isAdmin = isAdmin,
                        snackbarHostState = snackbarHostState,
                        createUserTrigger = createUserTrigger
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.navigate(MainRoute.Projects) {
                            popUpTo<MainRoute.Team> { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }

            composable<MainRoute.Profile> {
                ProfileRoute(
                    user = user,
                    onChangePasswordClick = {
                        navController.navigate(MainRoute.ChangePassword) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<MainRoute.ChangePassword> {
                ChangePasswordRoute(
                    onPasswordChanged = {
                        navController.popBackStack()
                        // Launch on shell scope so popBackStack() does not cancel the confirmation snackbar.
                        coroutineScope.launch {
                            snackbarHostState.showJustDoneItSnackbar(
                                message = getString(Res.string.auth_password_changed_snackbar),
                                tone = SnackbarTone.SUCCESS
                            )
                        }
                    }
                )
            }
        }
    }
}
