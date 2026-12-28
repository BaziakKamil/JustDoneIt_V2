package pl.kamilbaziak.justdoneit.ui.di

import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.di.sharedKmpModules
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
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
    themePreferenceStorage: ThemePreferenceStorage? = null
): Module = module {
    single<ThemePreferenceStorage> { themePreferenceStorage ?: InMemoryThemePreferenceStorage() }
    viewModel { SessionViewModel(sessionManager = get()) }
    viewModel { LoginViewModel(sessionManager = get()) }
    viewModel { PasswordRecoveryViewModel(sessionManager = get()) }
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

/**
 * Idempotently boots Koin with shared KMP and UI modules for non-Android entry points
 * (iOS `MainViewController` and Web `main`).
 */
fun ensureJustDoneItKoinStarted(
    apiBaseUrl: String,
    allowCleartextHttp: Boolean = false
) {
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return
    startKoin {
        modules(
            sharedKmpModules(
                config = ApiClientConfig(
                    baseUrl = apiBaseUrl,
                    allowCleartextHttp = allowCleartextHttp
                )
            ) + sharedUiModule + projectDetailUiModule()
        )
    }
}
