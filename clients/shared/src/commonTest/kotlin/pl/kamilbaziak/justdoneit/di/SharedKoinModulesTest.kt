/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.di

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.auth.SessionState
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.domain.NotificationsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.security.InMemoryTokenStorage
import pl.kamilbaziak.justdoneit.ui.di.projectDetailUiModule
import pl.kamilbaziak.justdoneit.ui.di.sharedUiModule
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentImageLoaderHolder
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenResult
import pl.kamilbaziak.justdoneit.ui.platform.PlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.viewmodel.ChangePasswordViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.LoginViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.NotificationsViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PasswordRecoveryViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.PoolViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProfileViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectDetailViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectsListViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.SessionViewModel
import pl.kamilbaziak.justdoneit.ui.viewmodel.TeamViewModel

class SharedKoinModulesTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun koinGraphWiresAuthDataDomainResetsNotificationsOnLogoutAndGuardsSessionGeneration() = runTest {
        var triggerPasswordChangeOnProjects = false
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Post && path == "/api/v1/auth/login" -> respondJson(
                    """{"accessToken":"at-1","refreshToken":"rt-1","expiresInSeconds":900,"user":{"id":"u-sup","username":"m.kowalski","fullName":"Marek Kowalski","specialization":"Supervisor","role":"SUPERVISOR","mustChangePassword":false,"isActive":true}}"""
                )
                request.method == HttpMethod.Post && path == "/api/v1/auth/logout" ->
                    respond(content = "", status = HttpStatusCode.NoContent)
                request.method == HttpMethod.Get && path == "/api/v1/projects" -> {
                    assertEquals("Bearer at-1", request.headers[HttpHeaders.Authorization])
                    if (triggerPasswordChangeOnProjects) {
                        respond(
                            content = """{"status":403,"title":"Forbidden","code":"PASSWORD_CHANGE_REQUIRED","detail":"Must change password"}""",
                            status = HttpStatusCode.Forbidden,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                        )
                    } else {
                        respondJson(
                            """{"content":[{"id":"p-1","title":"Office","address":"Park 4","status":"IN_PROGRESS","supervisorId":"u-sup","createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}],"page":0,"size":20,"totalElements":1,"totalPages":1}"""
                        )
                    }
                }
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1" -> respondJson(
                    """{"id":"p-1","title":"Office","address":"Park 4","description":"Office remodel","status":"IN_PROGRESS","supervisorId":"u-sup","createdById":"u-admin","createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z","stages":[{"id":"s-1","projectId":"p-1","title":"Main","toolsToBring":[],"status":"IN_PROGRESS","sortOrder":1,"assignments":[]}],"counters":{"totalStages":1,"completedStages":0,"activeAssignmentsCount":0}}"""
                )
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/material-requests" ->
                    respondJson("""{"content":[],"page":0,"size":50,"totalElements":0,"totalPages":0}""")
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/comments" ->
                    respondJson("""{"content":[],"page":0,"size":50,"totalElements":0,"totalPages":0}""")
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/attachments" ->
                    respondJson("""{"content":[],"page":0,"size":50,"totalElements":0,"totalPages":0}""")
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/attachments/att-1/content" -> {
                    assertEquals("Bearer at-1", request.headers[HttpHeaders.Authorization])
                    assertEquals("*/*", request.headers[HttpHeaders.Accept])
                    respond(
                        content = byteArrayOf(1, 2, 3),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                    )
                }
                request.method == HttpMethod.Get && path == "/api/v1/notifications" ->
                    respondJson(
                        """{"items":[{"id":"n-1","type":"MATERIAL_REQUEST_CREATED","title":"Need paint","body":"White 10L","projectId":"p-1","isRead":false,"createdAt":"2026-01-01T00:00:00Z"}],"unreadCount":4,"page":0,"size":20,"totalElements":1,"totalPages":1}"""
                    )
                request.method == HttpMethod.Get && path == "/api/v1/users" ->
                    respondJson("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }

        var cacheClearCalls = 0
        val recordingFileBridge = object : PlatformFileBridge {
            override val isFilePickerSupported: Boolean = true
            override suspend fun openDownloadedAttachment(
                attachmentId: String,
                downloadedAttachment: DownloadedAttachment,
                fallbackFileName: String,
                fallbackMimeType: String
            ): AttachmentOpenResult = AttachmentOpenResult.Opened

            override fun clearCachedAttachments() {
                cacheClearCalls += 1
            }
        }

        val koinApp = koinApplication {
            modules(
                sharedKmpModules(
                    config = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1"),
                    tokenStorage = InMemoryTokenStorage(),
                    engine = engine
                ) + projectDetailUiModule(platformFileBridge = recordingFileBridge)
            )
        }
        try {
            val koin = koinApp.koin
            val sessionManager = koin.get<SessionManager>()
            val projectsList = koin.get<ProjectsListStateHolder>()
            val projectsListSecond = koin.get<ProjectsListStateHolder>()
            assertNotSame(projectsList, projectsListSecond)

            val projectDetails = koin.get<ProjectDetailsStateHolder> { parametersOf("p-1") }
            val notifications = koin.get<NotificationsStateHolder>()
            assertSame(notifications, koin.get<NotificationsStateHolder>())
            val teamStateHolder = koin.get<TeamStateHolder>()
            assertSame(teamStateHolder, koin.get<TeamStateHolder>())
            val usersRepository = koin.get<UsersRepository>()
            val imageLoaderHolder = koin.get<AttachmentImageLoaderHolder>()
            assertSame(imageLoaderHolder, koin.get<AttachmentImageLoaderHolder>())
            // Deliberately do NOT call koin.get<PlatformFileBridge>() before logout to verify
            // createdAtStart = true registers the session-clear listener eagerly.

            assertIs<ApiResult.Success<*>>(sessionManager.login("m.kowalski", "StrongPass123!"))
            assertIs<SessionState.Authenticated>(sessionManager.sessionState.value)

            val mediaResponse = imageLoaderHolder.mediaHttpClient.get("projects/p-1/attachments/att-1/content")
            assertEquals(HttpStatusCode.OK, mediaResponse.status)

            assertIs<ApiResult.Success<*>>(projectsList.refresh())
            assertEquals(listOf("p-1"), projectsList.state.value.items.map { it.id })
            assertTrue(projectsList.state.value.permissions.canCreateProject)

            assertIs<ApiResult.Success<*>>(projectDetails.loadAll())
            assertTrue(projectDetails.state.value.permissions.isManager)
            assertTrue(projectDetails.state.value.permissions.canCloseProject)

            assertIs<ApiResult.Success<*>>(notifications.refresh())
            assertEquals(4L, notifications.state.value.unreadCount)
            assertEquals(1, notifications.state.value.items.size)

            assertIs<ApiResult.Success<*>>(usersRepository.listUsers())
            assertIs<ApiResult.Success<*>>(teamStateHolder.refresh())

            // Logout MUST automatically wipe singleton state holders to prevent cross-user leaks
            assertIs<ApiResult.Success<Unit>>(sessionManager.logout())
            assertEquals(0L, notifications.state.value.unreadCount)
            assertTrue(notifications.state.value.items.isEmpty())
            assertTrue(teamStateHolder.state.value.items.isEmpty())
            assertEquals(1, cacheClearCalls)

            // Re-login: stale generation password-change signal is ignored, current generation redirects
            val staleGen = sessionManager.currentAppliedGeneration()
            assertIs<ApiResult.Success<*>>(sessionManager.login("m.kowalski", "StrongPass123!"))
            sessionManager.onPasswordChangeRequired(requestGeneration = staleGen)
            assertIs<SessionState.Authenticated>(sessionManager.sessionState.value)

            triggerPasswordChangeOnProjects = true
            assertIs<ApiResult.Failure>(projectsList.refresh())
            assertIs<SessionState.MustChangePassword>(sessionManager.sessionState.value)
        } finally {
            koinApp.close()
            engine.close()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sharedUiModuleResolvesEveryViewModelAfterSplit() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val engine = MockEngine {
            respondJson("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")
        }
        val noopBridge = object : PlatformFileBridge {
            override val isFilePickerSupported: Boolean = false
            override suspend fun openDownloadedAttachment(
                attachmentId: String,
                downloadedAttachment: DownloadedAttachment,
                fallbackFileName: String,
                fallbackMimeType: String
            ): AttachmentOpenResult = AttachmentOpenResult.Opened

            override fun clearCachedAttachments() = Unit
        }
        val koinApp = koinApplication {
            modules(
                sharedKmpModules(
                    config = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1"),
                    tokenStorage = InMemoryTokenStorage(),
                    engine = engine
                ) + sharedUiModule() + projectDetailUiModule(platformFileBridge = noopBridge)
            )
        }
        try {
            val koin = koinApp.koin
            assertIs<SessionViewModel>(koin.get<SessionViewModel>())
            assertIs<LoginViewModel>(koin.get<LoginViewModel>())
            assertIs<PasswordRecoveryViewModel>(koin.get<PasswordRecoveryViewModel>())
            assertIs<ChangePasswordViewModel>(koin.get<ChangePasswordViewModel>())
            assertIs<ProfileViewModel>(koin.get<ProfileViewModel>())
            assertIs<ProjectsListViewModel>(koin.get<ProjectsListViewModel>())
            assertIs<PoolViewModel>(koin.get<PoolViewModel>())
            assertIs<NotificationsViewModel>(koin.get<NotificationsViewModel>())
            assertIs<TeamViewModel>(koin.get<TeamViewModel>())
            assertIs<ProjectDetailViewModel>(koin.get<ProjectDetailViewModel> { parametersOf("p-1") })
            runCurrent()
        } finally {
            koinApp.close()
            engine.close()
        }
    }

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.respondJson(body: String) =
        respond(
            content = body,
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        )
}
