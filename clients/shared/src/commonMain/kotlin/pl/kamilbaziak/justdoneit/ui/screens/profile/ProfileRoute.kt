/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProfileViewModel

@Composable
fun ProfileRoute(
    user: UserProfile,
    onChangePasswordClick: () -> Unit,
    viewModel: ProfileViewModel = koinViewModel()
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    ProfileScreen(
        user = user,
        themeMode = themeMode,
        isRefreshing = isRefreshing,
        errorMessage = errorMessage?.asString(),
        onThemeModeSelected = viewModel::setThemeMode,
        onChangePasswordClick = onChangePasswordClick,
        onRefreshClick = viewModel::refreshProfile,
        onLogoutClick = viewModel::logout
    )
}
