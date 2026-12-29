/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.security.CompanySlugStorage
import pl.kamilbaziak.justdoneit.security.InMemoryCompanySlugStorage
import pl.kamilbaziak.justdoneit.ui.theme.InMemoryThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.theme.ThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.NotificationsViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PoolViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProfileViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectsListViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.SessionViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.TeamViewModel

fun sharedUiModule(
    themePreferenceStorage: ThemePreferenceStorage? = null,
    companySlugStorage: CompanySlugStorage? = null
): Module = module {
    single<ThemePreferenceStorage> { themePreferenceStorage ?: InMemoryThemePreferenceStorage() }
    single<CompanySlugStorage> { companySlugStorage ?: InMemoryCompanySlugStorage() }
    viewModel { SessionViewModel(sessionManager = get()) }
    viewModel { LoginViewModel(sessionManager = get(), companySlugStorage = get()) }
    viewModel { PasswordRecoveryViewModel(sessionManager = get(), companySlugStorage = get()) }
    viewModel { ChangePasswordViewModel(sessionManager = get()) }
    viewModel { ProfileViewModel(sessionManager = get(), themePreferenceStorage = get()) }
    viewModel {
        val sessionManager: SessionManager = get()
        ProjectsListViewModel(
            stateHolder = get(),
            teamStateHolder = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull }
        )
    }
    viewModel { PoolViewModel(stateHolder = get()) }
    viewModel { NotificationsViewModel(stateHolder = get()) }
    viewModel { TeamViewModel(stateHolder = get()) }
}

val sharedUiModule: Module = sharedUiModule()
