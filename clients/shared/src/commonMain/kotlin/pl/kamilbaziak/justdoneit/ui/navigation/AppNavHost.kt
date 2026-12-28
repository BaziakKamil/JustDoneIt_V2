package pl.kamilbaziak.justdoneit.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.ic_justdoneit_logo_dark
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.auth.SessionState
import pl.kamilbaziak.justdoneit.auth.UnauthenticatedReason
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.RoleBadge
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveBottomSnackbarHost
import pl.kamilbaziak.justdoneit.ui.platform.AdaptiveTopBarCreateAction
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.screens.auth.ConfirmPasswordResetScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.ForceChangePasswordScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.ForgotPasswordScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.LoginScreen
import pl.kamilbaziak.justdoneit.ui.screens.notifications.NotificationsScreen
import pl.kamilbaziak.justdoneit.ui.screens.profile.ChangePasswordScreen
import pl.kamilbaziak.justdoneit.ui.screens.profile.ProfileScreen
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.ProjectDetailRoute
import pl.kamilbaziak.justdoneit.ui.screens.projects.CreateProjectSheet
import pl.kamilbaziak.justdoneit.ui.screens.projects.ProjectsListScreen
import pl.kamilbaziak.justdoneit.ui.screens.team.CreateUserSheet
import pl.kamilbaziak.justdoneit.ui.screens.team.EditUserSheet
import pl.kamilbaziak.justdoneit.ui.screens.team.TeamScreen
import pl.kamilbaziak.justdoneit.ui.screens.team.TempPasswordDialog
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.NotificationsViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PoolViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProfileViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectsListViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.SessionViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.TeamViewModel

private class ScopedViewModelStoreOwner(
    override val viewModelStore: ViewModelStore
) : ViewModelStoreOwner

/**
 * Provides an isolated [ViewModelStoreOwner] backed by [SessionViewModel] so child ViewModels
 * survive screen rotation while being cleared immediately whenever [scopeKey] changes.
 */
@Composable
private fun ScopedViewModelStore(
    sessionViewModel: SessionViewModel,
    scopeKey: Any,
    content: @Composable () -> Unit
) {
    val owner = remember(scopeKey, sessionViewModel) {
        ScopedViewModelStoreOwner(sessionViewModel.viewModelStoreFor(scopeKey))
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        content()
    }
}

@Composable
fun JustDoneItRoot(
    sessionViewModel: SessionViewModel = koinViewModel()
) {
    val sessionState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val restoreError by sessionViewModel.restoreError.collectAsStateWithLifecycle()
    val isRestoring by sessionViewModel.isRestoring.collectAsStateWithLifecycle()

    when (val state = sessionState) {
        SessionState.Loading -> SessionLoadingScreen(
            isRestoring = isRestoring,
            errorMessage = restoreError,
            onRetryClick = sessionViewModel::retryRestore
        )

        is SessionState.Unauthenticated -> key(state.reason) {
            ScopedViewModelStore(
                sessionViewModel = sessionViewModel,
                scopeKey = "auth-${state.reason}"
            ) {
                AuthNavHost(
                    initialReason = state.reason,
                    consumeSessionExpiredNotice = sessionViewModel::consumeSessionExpiredNotice
                )
            }
        }

        is SessionState.MustChangePassword -> key(state.user.id) {
            ScopedViewModelStore(
                sessionViewModel = sessionViewModel,
                scopeKey = "must-change-${state.user.id}"
            ) {
                ForceChangePasswordFlow(
                    user = state.user,
                    onLogoutClick = sessionViewModel::logout
                )
            }
        }

        is SessionState.Authenticated -> key(state.user.id) {
            ScopedViewModelStore(
                sessionViewModel = sessionViewModel,
                scopeKey = "authenticated-${state.user.id}"
            ) {
                AuthenticatedShell(user = state.user)
            }
        }
    }
}

@Composable
private fun SessionLoadingScreen(
    isRestoring: Boolean,
    errorMessage: String?,
    onRetryClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_justdoneit_logo_dark),
                    contentDescription = "Logo JustDoneIt",
                    modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.large)
                )
                Text(
                    text = "JustDoneIt",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground
                )
                if (errorMessage != null && !isRestoring) {
                    InlineErrorBanner(message = errorMessage)
                    Button(
                        onClick = onRetryClick,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ponów połączenie",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    CircularProgressIndicator(
                        color = colors.primary,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "Sprawdzanie sesji...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthNavHost(
    initialReason: UnauthenticatedReason,
    consumeSessionExpiredNotice: () -> Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val loginViewModel: LoginViewModel = koinViewModel()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(initialReason) {
        if (initialReason == UnauthenticatedReason.SESSION_EXPIRED && consumeSessionExpiredNotice()) {
            snackbarHostState.showJustDoneItSnackbar(
                message = "Twoja sesja wygasła. Zaloguj się ponownie.",
                tone = SnackbarTone.ERROR
            )
        }
    }

    NavHost(
        navController = navController,
        startDestination = AuthRoute.Login
    ) {
        composable<AuthRoute.Login> {
            val loginState by loginViewModel.uiState.collectAsStateWithLifecycle()
            LoginScreen(
                uiState = loginState,
                snackbarHostState = snackbarHostState,
                onUsernameChanged = loginViewModel::onUsernameChanged,
                onPasswordChanged = loginViewModel::onPasswordChanged,
                onTogglePasswordVisibility = loginViewModel::togglePasswordVisibility,
                onSubmit = loginViewModel::submit,
                onForgotPasswordClick = {
                    navController.navigate(AuthRoute.RecoveryGraph)
                }
            )
        }

        navigation<AuthRoute.RecoveryGraph>(
            startDestination = AuthRoute.ForgotPassword
        ) {
            composable<AuthRoute.ForgotPassword> { entry ->
                val parentEntry = remember(entry) {
                    navController.getBackStackEntry<AuthRoute.RecoveryGraph>()
                }
                val recoveryViewModel: PasswordRecoveryViewModel = koinViewModel(
                    viewModelStoreOwner = parentEntry
                )
                val state by recoveryViewModel.uiState.collectAsStateWithLifecycle()
                ForgotPasswordScreen(
                    uiState = state,
                    onIdentifierChanged = recoveryViewModel::onIdentifierChanged,
                    onSubmitRequest = recoveryViewModel::submitForgotPassword,
                    onProceedToConfirm = {
                        navController.navigate(AuthRoute.ConfirmPasswordReset)
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable<AuthRoute.ConfirmPasswordReset> { entry ->
                val parentEntry = remember(entry) {
                    navController.getBackStackEntry<AuthRoute.RecoveryGraph>()
                }
                val recoveryViewModel: PasswordRecoveryViewModel = koinViewModel(
                    viewModelStoreOwner = parentEntry
                )
                val state by recoveryViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(state.resetCompleted) {
                    if (state.resetCompleted) {
                        recoveryViewModel.consumeResetCompleted()
                        navController.popBackStack(route = AuthRoute.Login, inclusive = false)
                        coroutineScope.launch {
                            snackbarHostState.showJustDoneItSnackbar(
                                message = "Hasło zostało zmienione. Możesz się zalogować.",
                                tone = SnackbarTone.SUCCESS
                            )
                        }
                    }
                }

                ConfirmPasswordResetScreen(
                    uiState = state,
                    onIdentifierChanged = recoveryViewModel::onIdentifierChanged,
                    onResetCodeChanged = recoveryViewModel::onResetCodeChanged,
                    onNewPasswordChanged = recoveryViewModel::onNewPasswordChanged,
                    onConfirmPasswordChanged = recoveryViewModel::onConfirmPasswordChanged,
                    onToggleNewPasswordVisibility = recoveryViewModel::toggleNewPasswordVisibility,
                    onToggleConfirmPasswordVisibility = recoveryViewModel::toggleConfirmPasswordVisibility,
                    onSubmitConfirm = recoveryViewModel::submitConfirmReset,
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun ForceChangePasswordFlow(
    user: UserProfile,
    onLogoutClick: () -> Unit
) {
    val viewModel: ChangePasswordViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ForceChangePasswordScreen(
        user = user,
        uiState = state,
        onCurrentPasswordChanged = viewModel::onCurrentPasswordChanged,
        onNewPasswordChanged = viewModel::onNewPasswordChanged,
        onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
        onToggleCurrentPasswordVisibility = viewModel::toggleCurrentPasswordVisibility,
        onToggleNewPasswordVisibility = viewModel::toggleNewPasswordVisibility,
        onToggleConfirmPasswordVisibility = viewModel::toggleConfirmPasswordVisibility,
        onSubmit = viewModel::submit,
        onLogoutClick = onLogoutClick
    )
}

private data class BottomNavTab(
    val route: MainRoute,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(user: UserProfile) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val profileViewModel: ProfileViewModel = koinViewModel()
    val projectsViewModel: ProjectsListViewModel = koinViewModel()
    val poolViewModel: PoolViewModel = koinViewModel()
    val notificationsViewModel: NotificationsViewModel = koinViewModel()
    val teamViewModel: TeamViewModel = koinViewModel()

    val themeMode by profileViewModel.themeMode.collectAsStateWithLifecycle()
    val isRefreshingProfile by profileViewModel.isRefreshing.collectAsStateWithLifecycle()
    val profileError by profileViewModel.errorMessage.collectAsStateWithLifecycle()

    val projectsState by projectsViewModel.uiState.collectAsStateWithLifecycle()
    val createProjectFormState by projectsViewModel.createFormState.collectAsStateWithLifecycle()
    val poolState by poolViewModel.uiState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()
    val teamState by teamViewModel.uiState.collectAsStateWithLifecycle()
    val createUserFormState by teamViewModel.createFormState.collectAsStateWithLifecycle()
    val editUserFormState by teamViewModel.editFormState.collectAsStateWithLifecycle()
    val pendingResetUser by teamViewModel.pendingResetUser.collectAsStateWithLifecycle()
    val tempPasswordDialog by teamViewModel.tempPasswordDialog.collectAsStateWithLifecycle()

    LaunchedEffect(projectsViewModel, poolViewModel, notificationsViewModel, teamViewModel) {
        launch {
            projectsViewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message, event.tone)
            }
        }
        launch {
            poolViewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message, event.tone)
            }
        }
        launch {
            notificationsViewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message, event.tone)
            }
        }
        launch {
            teamViewModel.snackbarEvents.collect { event ->
                snackbarHostState.showJustDoneItSnackbar(event.message, event.tone)
            }
        }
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
    val tabs = remember(isManager) {
        if (isManager) {
            listOf(
                BottomNavTab(MainRoute.Projects, "Projekty", Icons.AutoMirrored.Rounded.Assignment),
                BottomNavTab(MainRoute.Pool, "Pula", Icons.Rounded.Workspaces),
                BottomNavTab(MainRoute.Notifications, "Alerty", Icons.Rounded.Notifications),
                BottomNavTab(MainRoute.Team, "Zespół", Icons.Rounded.Group)
            )
        } else {
            listOf(
                BottomNavTab(MainRoute.Projects, "Projekty", Icons.AutoMirrored.Rounded.Assignment),
                BottomNavTab(MainRoute.Pool, "Pula", Icons.Rounded.Workspaces),
                BottomNavTab(MainRoute.Notifications, "Alerty", Icons.Rounded.Notifications),
                BottomNavTab(MainRoute.Profile, "Profil", Icons.Rounded.Person)
            )
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isOnChangePassword = currentDestination?.hasRoute<MainRoute.ChangePassword>() == true
    val isOnProfile = currentDestination?.hasRoute<MainRoute.Profile>() == true
    val isOnProjects = currentDestination?.hasRoute<MainRoute.Projects>() == true
    val isOnPool = currentDestination?.hasRoute<MainRoute.Pool>() == true
    val isOnNotifications = currentDestination?.hasRoute<MainRoute.Notifications>() == true
    val isOnTeam = currentDestination?.hasRoute<MainRoute.Team>() == true
    val isOnProjectDetail = currentDestination?.hasRoute<MainRoute.ProjectDetail>() == true

    val showBackArrow = isOnChangePassword || (isManager && isOnProfile)
    val showTopBarProfileAction = isManager && !isOnProfile && !isOnChangePassword
    val showTopBarCreateProject = isOnProjects && isManager
    val showTopBarCreateUser = isOnTeam && isAdmin

    val topBarTitle = when {
        isOnChangePassword -> "Zmiana hasła"
        isOnProfile -> "Mój profil"
        isOnPool -> "Wolna pula"
        isOnNotifications -> "Powiadomienia"
        isOnTeam -> "Zespół"
        else -> "Projekty"
    }

    val colors = MaterialTheme.colorScheme
    val extendedColors = JustDoneItTheme.extendedColors

    fun navigateToTab(route: MainRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background,
        snackbarHost = { AdaptiveBottomSnackbarHost(snackbarHostState) },
        topBar = {
            if (!isOnProjectDetail) {
                TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    if (showBackArrow) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Wróć"
                            )
                        }
                    }
                },
                actions = {
                    RoleBadge(
                        role = user.role,
                        modifier = Modifier.padding(
                            end = if (showTopBarProfileAction || showTopBarCreateProject || showTopBarCreateUser) {
                                4.dp
                            } else {
                                16.dp
                            }
                        )
                    )
                    if (showTopBarCreateProject) {
                        AdaptiveTopBarCreateAction(
                            contentDescription = "Nowy projekt",
                            onClick = projectsViewModel::openCreateSheet
                        )
                    }
                    if (showTopBarCreateUser) {
                        AdaptiveTopBarCreateAction(
                            contentDescription = "Dodaj pracownika",
                            onClick = teamViewModel::openCreateUserSheet
                        )
                    }
                    if (showTopBarProfileAction) {
                        IconButton(onClick = { navController.navigate(MainRoute.Profile) }) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "Otwórz profil"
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
        },
        bottomBar = {
            if (!isOnChangePassword && !isOnProjectDetail) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = colors.outlineVariant)
                    NavigationBar(
                        containerColor = colors.surface,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                MainRoute.Projects -> isOnProjects
                                MainRoute.Pool -> isOnPool
                                MainRoute.Notifications -> isOnNotifications
                                MainRoute.Team -> isOnTeam
                                MainRoute.Profile -> isOnProfile
                                MainRoute.ChangePassword,
                                is MainRoute.ProjectDetail -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    when (tab.route) {
                                        MainRoute.Pool -> BadgedBox(
                                            badge = {
                                                if (poolState.totalElements > 0L) {
                                                    Badge(
                                                        containerColor = colors.secondary,
                                                        contentColor = colors.onSecondary
                                                    ) {
                                                        Text(
                                                            text = formatBadgeCount(poolState.totalElements),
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
                                                if (notificationsState.unreadCount > 0L) {
                                                    Badge(
                                                        containerColor = extendedColors.accentMuted,
                                                        contentColor = colors.onPrimary
                                                    ) {
                                                        Text(
                                                            text = formatBadgeCount(notificationsState.unreadCount),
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
                                        text = tab.label,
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
                ProjectsListScreen(
                    uiState = projectsState,
                    showViewFilters = true,
                    isPoolMode = false,
                    onViewSelected = projectsViewModel::selectView,
                    onSearchQueryChanged = projectsViewModel::onSearchQueryChanged,
                    onSearchSubmit = projectsViewModel::submitSearch,
                    onRefresh = projectsViewModel::refresh,
                    onLoadNextPage = projectsViewModel::loadNextPage,
                    onProjectClick = { project ->
                        navController.navigate(MainRoute.ProjectDetail(project.id)) {
                            launchSingleTop = true
                        }
                    },
                    onClaimProject = projectsViewModel::claimProject,
                    onNavigateToPool = { navigateToTab(MainRoute.Pool) }
                )
            }
            composable<MainRoute.Pool> {
                ProjectsListScreen(
                    uiState = poolState,
                    showViewFilters = false,
                    isPoolMode = true,
                    onViewSelected = {},
                    onSearchQueryChanged = poolViewModel::onSearchQueryChanged,
                    onSearchSubmit = poolViewModel::submitSearch,
                    onRefresh = poolViewModel::refresh,
                    onLoadNextPage = poolViewModel::loadNextPage,
                    onProjectClick = { project ->
                        navController.navigate(MainRoute.ProjectDetail(project.id)) {
                            launchSingleTop = true
                        }
                    },
                    onClaimProject = poolViewModel::claimProject
                )
            }
            composable<MainRoute.Notifications> {
                NotificationsScreen(
                    uiState = notificationsState,
                    onUnreadOnlyChanged = notificationsViewModel::setUnreadOnly,
                    onRefresh = notificationsViewModel::refresh,
                    onLoadNextPage = notificationsViewModel::loadNextPage,
                    onMarkAllAsRead = notificationsViewModel::markAllAsRead,
                    onNotificationClick = { notification ->
                        if (!notification.isRead) {
                            notificationsViewModel.markAsRead(notification.id)
                        }
                        notification.projectId?.let { targetProjectId ->
                            navController.navigate(MainRoute.ProjectDetail(targetProjectId)) {
                                launchSingleTop = true
                            }
                        }
                    }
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
                    TeamScreen(
                        uiState = teamState,
                        onSearchQueryChanged = teamViewModel::onSearchQueryChanged,
                        onSearchSubmit = teamViewModel::submitSearch,
                        onRoleFilterSelected = teamViewModel::setRoleFilter,
                        onActiveFilterSelected = teamViewModel::setActiveFilter,
                        onRefresh = teamViewModel::refresh,
                        onLoadNextPage = teamViewModel::loadNextPage,
                        onEditUserClick = teamViewModel::openEditUserSheet,
                        onResetPasswordClick = teamViewModel::requestPasswordReset,
                        onToggleActiveClick = teamViewModel::toggleUserActive
                    )
                }
            }
            composable<MainRoute.Profile> {
                ProfileScreen(
                    user = user,
                    themeMode = themeMode,
                    isRefreshing = isRefreshingProfile,
                    errorMessage = profileError,
                    onThemeModeSelected = profileViewModel::setThemeMode,
                    onChangePasswordClick = { navController.navigate(MainRoute.ChangePassword) },
                    onRefreshClick = profileViewModel::refreshProfile,
                    onLogoutClick = profileViewModel::logout
                )
            }
            composable<MainRoute.ChangePassword> {
                val changePasswordViewModel: ChangePasswordViewModel = koinViewModel()
                val state by changePasswordViewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(state.succeeded) {
                    if (state.succeeded) {
                        changePasswordViewModel.consumeSucceeded()
                        navController.popBackStack()
                        // Launch on shell scope so popBackStack() does not cancel the confirmation snackbar.
                        coroutineScope.launch {
                            snackbarHostState.showJustDoneItSnackbar(
                                message = "Hasło zostało zmienione. Pozostałe sesje zostały wylogowane.",
                                tone = SnackbarTone.SUCCESS
                            )
                        }
                    }
                }
                ChangePasswordScreen(
                    uiState = state,
                    onCurrentPasswordChanged = changePasswordViewModel::onCurrentPasswordChanged,
                    onNewPasswordChanged = changePasswordViewModel::onNewPasswordChanged,
                    onConfirmPasswordChanged = changePasswordViewModel::onConfirmPasswordChanged,
                    onToggleCurrentPasswordVisibility = changePasswordViewModel::toggleCurrentPasswordVisibility,
                    onToggleNewPasswordVisibility = changePasswordViewModel::toggleNewPasswordVisibility,
                    onToggleConfirmPasswordVisibility = changePasswordViewModel::toggleConfirmPasswordVisibility,
                    onSubmit = changePasswordViewModel::submit
                )
            }
        }
    }

    if (isManager) {
        CreateProjectSheet(
            state = createProjectFormState,
            onDismiss = projectsViewModel::dismissCreateSheet,
            onTitleChanged = projectsViewModel::onCreateTitleChanged,
            onAddressChanged = projectsViewModel::onCreateAddressChanged,
            onDescriptionChanged = projectsViewModel::onCreateDescriptionChanged,
            onSupervisorSelected = projectsViewModel::onCreateSupervisorSelected,
            onStartDateChanged = projectsViewModel::onCreateStartDateChanged,
            onPlannedEndDateChanged = projectsViewModel::onCreatePlannedEndDateChanged,
            onMainStageTitleChanged = projectsViewModel::onCreateMainStageTitleChanged,
            onToolsInputChanged = projectsViewModel::onCreateToolsInputChanged,
            onSubmit = projectsViewModel::submitCreateProject
        )
    }

    if (isAdmin) {
        CreateUserSheet(
            state = createUserFormState,
            onDismiss = teamViewModel::dismissCreateUserSheet,
            onUsernameChanged = teamViewModel::onCreateUsernameChanged,
            onFullNameChanged = teamViewModel::onCreateFullNameChanged,
            onSpecializationChanged = teamViewModel::onCreateSpecializationChanged,
            onRoleSelected = teamViewModel::onCreateRoleSelected,
            onEmailChanged = teamViewModel::onCreateEmailChanged,
            onPhoneChanged = teamViewModel::onCreatePhoneChanged,
            onSubmit = teamViewModel::submitCreateUser
        )

        EditUserSheet(
            state = editUserFormState,
            onDismiss = teamViewModel::dismissEditUserSheet,
            onFullNameChanged = teamViewModel::onEditFullNameChanged,
            onSpecializationChanged = teamViewModel::onEditSpecializationChanged,
            onRoleSelected = teamViewModel::onEditRoleSelected,
            onEmailChanged = teamViewModel::onEditEmailChanged,
            onPhoneChanged = teamViewModel::onEditPhoneChanged,
            onActiveChanged = teamViewModel::onEditActiveChanged,
            onSubmit = teamViewModel::submitEditUser
        )

        pendingResetUser?.let { target ->
            AlertDialog(
                onDismissRequest = teamViewModel::dismissPasswordResetConfirmation,
                containerColor = colors.surface,
                title = {
                    Text(
                        text = "Zresetować hasło?",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface
                    )
                },
                text = {
                    Text(
                        text = "Wygenerujemy nowe hasło tymczasowe dla ${target.fullName} (@${target.username}) i natychmiast wylogujemy wszystkie aktywne urządzenia tego użytkownika.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = teamViewModel::dismissPasswordResetConfirmation,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Anuluj", style = MaterialTheme.typography.labelLarge)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = teamViewModel::confirmPasswordReset,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Resetuj hasło", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }

        TempPasswordDialog(
            data = tempPasswordDialog,
            onDismiss = teamViewModel::dismissTempPasswordDialog
        )
    }
}

private fun formatBadgeCount(count: Long): String =
    if (count > 99L) "99+" else count.toString()
