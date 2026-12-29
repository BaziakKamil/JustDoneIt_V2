/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.auth_password_reset_success_snackbar
import justdoneit.shared.generated.resources.auth_session_expired_snackbar
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import pl.kamilbaziak.justdoneit.auth.UnauthenticatedReason
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone
import pl.kamilbaziak.justdoneit.ui.platform.showJustDoneItSnackbar
import pl.kamilbaziak.justdoneit.ui.screens.auth.ConfirmPasswordResetRoute
import pl.kamilbaziak.justdoneit.ui.screens.auth.ForgotPasswordRoute
import pl.kamilbaziak.justdoneit.ui.screens.auth.LoginRoute

@Composable
internal fun AuthNavHost(
    initialReason: UnauthenticatedReason,
    consumeSessionExpiredNotice: () -> Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(initialReason) {
        if (initialReason == UnauthenticatedReason.SESSION_EXPIRED && consumeSessionExpiredNotice()) {
            snackbarHostState.showJustDoneItSnackbar(
                message = getString(Res.string.auth_session_expired_snackbar),
                tone = SnackbarTone.ERROR
            )
        }
    }

    NavHost(
        navController = navController,
        startDestination = AuthRoute.Login
    ) {
        composable<AuthRoute.Login> {
            LoginRoute(
                snackbarHostState = snackbarHostState,
                onForgotPasswordClick = {
                    navController.navigate(AuthRoute.RecoveryGraph) {
                        launchSingleTop = true
                    }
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
                ForgotPasswordRoute(
                    recoveryStoreOwner = parentEntry,
                    onProceedToConfirm = {
                        navController.navigate(AuthRoute.ConfirmPasswordReset) {
                            launchSingleTop = true
                        }
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable<AuthRoute.ConfirmPasswordReset> { entry ->
                val parentEntry = remember(entry) {
                    navController.getBackStackEntry<AuthRoute.RecoveryGraph>()
                }
                ConfirmPasswordResetRoute(
                    recoveryStoreOwner = parentEntry,
                    onResetCompleted = {
                        navController.popBackStack(route = AuthRoute.Login, inclusive = false)
                        coroutineScope.launch {
                            snackbarHostState.showJustDoneItSnackbar(
                                message = getString(Res.string.auth_password_reset_success_snackbar),
                                tone = SnackbarTone.SUCCESS
                            )
                        }
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}
