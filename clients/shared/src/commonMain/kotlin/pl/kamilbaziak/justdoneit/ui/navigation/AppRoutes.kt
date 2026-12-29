/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AuthRoute {
    @Serializable
    data object Login : AuthRoute

    @Serializable
    data object RecoveryGraph : AuthRoute

    @Serializable
    data object ForgotPassword : AuthRoute

    @Serializable
    data object ConfirmPasswordReset : AuthRoute
}

sealed interface MainRoute {
    @Serializable
    data object Projects : MainRoute

    @Serializable
    data object Pool : MainRoute

    @Serializable
    data object Notifications : MainRoute

    @Serializable
    data object Team : MainRoute

    @Serializable
    data object Profile : MainRoute

    @Serializable
    data object ChangePassword : MainRoute

    @Serializable
    data class ProjectDetail(val projectId: String) : MainRoute
}
