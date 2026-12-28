package pl.kamilbaziak.justdoneit.di

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose
import pl.kamilbaziak.justdoneit.auth.AuthApi
import pl.kamilbaziak.justdoneit.auth.AuthRepository
import pl.kamilbaziak.justdoneit.auth.AuthSessionFactory
import pl.kamilbaziak.justdoneit.auth.AuthenticatedClientBundle
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.data.AttachmentsApi
import pl.kamilbaziak.justdoneit.data.AttachmentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultAttachmentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultMaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultNotificationsRepository
import pl.kamilbaziak.justdoneit.data.DefaultProjectsRepository
import pl.kamilbaziak.justdoneit.data.DefaultUsersRepository
import pl.kamilbaziak.justdoneit.data.KtorAttachmentsApi
import pl.kamilbaziak.justdoneit.data.KtorMaterialsAndCommentsApi
import pl.kamilbaziak.justdoneit.data.KtorNotificationsApi
import pl.kamilbaziak.justdoneit.data.KtorProjectsApi
import pl.kamilbaziak.justdoneit.data.KtorUsersApi
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsApi
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.NotificationsApi
import pl.kamilbaziak.justdoneit.data.NotificationsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsApi
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.data.UsersApi
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.domain.NotificationsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.network.UuidIdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.security.TokenStorage
import pl.kamilbaziak.justdoneit.security.createPlatformTokenStorage

/**
 * Provides networking, Ktor [HttpClient] with Bearer refresh coordination, [TokenStorage],
 * [AuthRepository], [SessionManager], and [IdempotencyKeyGenerator].
 *
 * When a caller passes an external [engine] (e.g., `MockEngine` in tests), the caller owns
 * closing that engine because Ktor's `HttpClient.close()` does not close externally supplied
 * engines.
 */
fun sharedNetworkAndAuthModule(
    config: ApiClientConfig,
    tokenStorage: TokenStorage? = null,
    engine: HttpClientEngine? = null,
    json: Json = DefaultApiJson,
    idempotencyKeyGenerator: IdempotencyKeyGenerator = UuidIdempotencyKeyGenerator
): Module = module {
    single { config }
    single { json }
    single<IdempotencyKeyGenerator> { idempotencyKeyGenerator }
    single<TokenStorage> { tokenStorage ?: createPlatformTokenStorage() }
    single<AuthenticatedClientBundle> {
        AuthSessionFactory.create(
            config = get(),
            tokenStorage = get(),
            engine = engine,
            json = get()
        )
    } onClose { it?.close() }
    single<HttpClient> { get<AuthenticatedClientBundle>().httpClient }
    single<AuthApi> { get<AuthenticatedClientBundle>().authApi }
    single<AuthRepository> { get<AuthenticatedClientBundle>().authRepository }
    single<SessionManager> { get<AuthenticatedClientBundle>().sessionManager }
}

/**
 * Provides all `/api/v1` Ktor API clients and domain repositories.
 */
val sharedDataModule: Module = module {
    single<ProjectsApi> { KtorProjectsApi(httpClient = get(), json = get()) }
    single<MaterialsAndCommentsApi> { KtorMaterialsAndCommentsApi(httpClient = get(), json = get()) }
    single<NotificationsApi> { KtorNotificationsApi(httpClient = get(), json = get()) }
    single<AttachmentsApi> { KtorAttachmentsApi(httpClient = get(), json = get()) }
    single<UsersApi> { KtorUsersApi(httpClient = get(), json = get()) }

    single<ProjectsRepository> { DefaultProjectsRepository(projectsApi = get()) }
    single<MaterialsAndCommentsRepository> { DefaultMaterialsAndCommentsRepository(api = get()) }
    single<NotificationsRepository> { DefaultNotificationsRepository(api = get()) }
    single<AttachmentsRepository> { DefaultAttachmentsRepository(api = get()) }
    single<UsersRepository> { DefaultUsersRepository(api = get()) }
}

/**
 * Provides shared UI-agnostic `StateFlow` state holders wired to repositories and [SessionManager].
 */
val sharedDomainModule: Module = module {
    factory {
        val sessionManager: SessionManager = get()
        ProjectsListStateHolder(
            projectsRepository = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        )
    }

    factory { (projectId: String) ->
        val sessionManager: SessionManager = get()
        ProjectDetailsStateHolder(
            projectId = projectId,
            projectsRepository = get(),
            materialsAndCommentsRepository = get(),
            attachmentsRepository = get(),
            idempotencyKeyGenerator = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        )
    }

    single {
        val sessionManager: SessionManager = get()
        NotificationsStateHolder(
            notificationsRepository = get(),
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        ).also { holder ->
            sessionManager.addOnSessionClearedListener { holder.reset() }
        }
    }

    single {
        val sessionManager: SessionManager = get()
        TeamStateHolder(
            usersRepository = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        ).also { holder ->
            sessionManager.addOnSessionClearedListener { holder.reset() }
        }
    }
}

/**
 * Convenience aggregator returning all shared KMP modules using a platform [TokenStorage],
 * without exposing optional Ktor/Serialization default parameter types to app modules.
 */
fun sharedKmpModules(
    config: ApiClientConfig,
    tokenStorage: TokenStorage
): List<Module> = sharedKmpModules(
    config = config,
    tokenStorage = tokenStorage,
    engine = null,
    json = DefaultApiJson,
    idempotencyKeyGenerator = UuidIdempotencyKeyGenerator
)

/**
 * Convenience aggregator returning all shared KMP modules for Android, iOS, Web, and tests.
 */
fun sharedKmpModules(
    config: ApiClientConfig,
    tokenStorage: TokenStorage? = null,
    engine: HttpClientEngine? = null,
    json: Json = DefaultApiJson,
    idempotencyKeyGenerator: IdempotencyKeyGenerator = UuidIdempotencyKeyGenerator
): List<Module> = listOf(
    sharedNetworkAndAuthModule(
        config = config,
        tokenStorage = tokenStorage,
        engine = engine,
        json = json,
        idempotencyKeyGenerator = idempotencyKeyGenerator
    ),
    sharedDataModule,
    sharedDomainModule
)
