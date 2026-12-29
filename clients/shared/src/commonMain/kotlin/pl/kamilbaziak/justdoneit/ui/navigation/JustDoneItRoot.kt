/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.auth.SessionState
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.platform.LocalPlatformStyle
import pl.kamilbaziak.justdoneit.ui.platform.PlatformStyle
import pl.kamilbaziak.justdoneit.ui.screens.auth.ForceChangePasswordRoute
import pl.kamilbaziak.justdoneit.ui.screens.auth.SessionLoadingScreen
import pl.kamilbaziak.justdoneit.ui.screens.auth.SuperAdminWebOnlyScreen
import pl.kamilbaziak.justdoneit.ui.viewmodel.SessionViewModel

private fun isBlockedOnMobile(user: UserProfile, platformStyle: PlatformStyle): Boolean =
    user.role == UserRole.SUPER_ADMIN && platformStyle != PlatformStyle.WebOffice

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
    content: @Composable (ViewModelStoreOwner) -> Unit
) {
    val owner = remember(scopeKey, sessionViewModel) {
        ScopedViewModelStoreOwner(sessionViewModel.viewModelStoreFor(scopeKey))
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        content(owner)
    }
}

@Composable
fun JustDoneItRoot(
    sessionViewModel: SessionViewModel = koinViewModel()
) {
    val sessionState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val restoreError by sessionViewModel.restoreError.collectAsStateWithLifecycle()
    val isRestoring by sessionViewModel.isRestoring.collectAsStateWithLifecycle()
    val platformStyle = LocalPlatformStyle.current

    when (val state = sessionState) {
        SessionState.Loading -> SessionLoadingScreen(
            restoreError = restoreError?.asString(),
            isRestoring = isRestoring,
            onRetry = sessionViewModel::retryRestore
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

        is SessionState.MustChangePassword -> if (isBlockedOnMobile(state.user, platformStyle)) {
            ScopedViewModelStore(
                sessionViewModel = sessionViewModel,
                scopeKey = "super-admin-web-only-${state.user.id}"
            ) {
                SuperAdminWebOnlyScreen(
                    user = state.user,
                    onLogoutClick = sessionViewModel::logout
                )
            }
        } else {
            key(state.user.id, state.user.companyId) {
                ScopedViewModelStore(
                    sessionViewModel = sessionViewModel,
                    scopeKey = "must-change-${state.user.id}-${state.user.companyId}"
                ) {
                    ForceChangePasswordRoute(
                        user = state.user,
                        onLogoutClick = sessionViewModel::logout
                    )
                }
            }
        }

        is SessionState.Authenticated -> if (isBlockedOnMobile(state.user, platformStyle)) {
            ScopedViewModelStore(
                sessionViewModel = sessionViewModel,
                scopeKey = "super-admin-web-only-${state.user.id}"
            ) {
                SuperAdminWebOnlyScreen(
                    user = state.user,
                    onLogoutClick = sessionViewModel::logout
                )
            }
        } else {
            key(state.user.id, state.user.companyId, state.user.role) {
                ScopedViewModelStore(
                    sessionViewModel = sessionViewModel,
                    scopeKey = "authenticated-${state.user.id}-${state.user.companyId}-${state.user.role}"
                ) { shellOwner ->
                    MainScaffold(
                        user = state.user,
                        shellViewModelStoreOwner = shellOwner
                    )
                }
            }
        }
    }
}
