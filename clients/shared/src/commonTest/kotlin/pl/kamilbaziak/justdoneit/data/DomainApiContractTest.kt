/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.model.AssignUsersRequest
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CompleteStageRequest
import pl.kamilbaziak.justdoneit.model.CreateMaterialRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectCommentRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationListResponse
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.UpdateMaterialRequestStatusRequest
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiHeaders
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.HttpClientFactory
import pl.kamilbaziak.justdoneit.network.UuidIdempotencyKeyGenerator

class DomainApiContractTest {

    private val config = ApiClientConfig(
        baseUrl = "https://api.justdoneit.test/api/v1"
    )

    @Test
    fun projectsApiSendsExpectedEndpointsQueryParamsAndBodies() = runTest {
        val captured = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            captured += request
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/api/v1/projects" -> respondJson(
                    """{"content":[{"id":"p-1","title":"Bathroom","address":"Main 1","status":"PLANNED","supervisorId":"u-sup","supervisorFullName":"Marek Kowalski","mainStageId":"s-1","activeAssignmentsCount":0,"openMaterialRequestsCount":2,"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}],"page":0,"size":20,"totalElements":1,"totalPages":1}"""
                )
                request.method == HttpMethod.Post && path == "/api/v1/projects" -> respondJson(
                    PROJECT_DETAILS_JSON,
                    HttpStatusCode.Created
                )
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1" -> respondJson(
                    PROJECT_DETAILS_JSON
                )
                request.method == HttpMethod.Patch && path == "/api/v1/projects/p-1" -> respondJson(
                    PROJECT_DETAILS_JSON
                )
                request.method == HttpMethod.Patch && path == "/api/v1/projects/p-1/status" -> respondJson(
                    PROJECT_DETAILS_JSON
                )
                request.method == HttpMethod.Patch && path == "/api/v1/projects/p-1/stages/s-1" -> respondJson(
                    STAGE_DETAILS_JSON
                )
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/stages/s-1/claim" -> respondJson(
                    """{"id":"a-1","stageId":"s-1","userId":"u-1","assignmentSource":"SELF_CLAIMED"}"""
                )
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/stages/s-1/assignments" -> respondJson(
                    """[{"id":"a-1","stageId":"s-1","userId":"u-1","assignedById":"u-sup","assignmentSource":"ASSIGNED"}]"""
                )
                request.method == HttpMethod.Delete && path == "/api/v1/projects/p-1/stages/s-1/assignments/u-1" -> respond(
                    content = "",
                    status = HttpStatusCode.NoContent
                )
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/stages/s-1/start" -> respondJson(
                    STAGE_DETAILS_JSON
                )
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/stages/s-1/complete" -> respondJson(
                    STAGE_DETAILS_JSON
                )
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }

        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorProjectsApi(client)

            val listResult = assertIs<ApiResult.Success<pl.kamilbaziak.justdoneit.model.PageResponse<pl.kamilbaziak.justdoneit.model.ProjectSummary>>>(
                api.listProjects(
                    view = ProjectView.POOL,
                    assignedToMe = true,
                    supervisorId = "u-sup",
                    search = "bath",
                    page = 1,
                    size = 10,
                    sort = "createdAt,desc"
                )
            )
            val card = listResult.data.content.single()
            assertEquals("Marek Kowalski", card.supervisorFullName)
            assertEquals("s-1", card.mainStageId)
            assertEquals(0, card.activeAssignmentsCount)
            assertEquals(2, card.openMaterialRequestsCount)
            val listUrl = captured.last().url
            assertEquals("POOL", listUrl.parameters["view"])
            assertEquals("true", listUrl.parameters["assignedToMe"])
            assertEquals("u-sup", listUrl.parameters["supervisorId"])
            assertEquals("bath", listUrl.parameters["search"])
            assertEquals("1", listUrl.parameters["page"])
            assertEquals("10", listUrl.parameters["size"])
            assertEquals("createdAt,desc", listUrl.parameters["sort"])

            assertIs<ApiResult.Success<*>>(
                api.createProject(
                    CreateProjectRequest(
                        title = "Bathroom",
                        address = "Main 1",
                        description = "Full renovation",
                        supervisorId = "u-sup",
                        toolsToBring = listOf("Laser level")
                    )
                )
            )
            assertIs<ApiResult.Success<*>>(api.getProjectDetails("p-1"))
            assertIs<ApiResult.Success<*>>(api.updateProject("p-1", UpdateProjectRequest(title = "Updated")))
            assertIs<ApiResult.Success<*>>(
                api.changeProjectStatus(
                    "p-1",
                    ChangeProjectStatusRequest(status = ProjectStatus.DELAYED, reason = "Supplier delay")
                )
            )
            assertIs<ApiResult.Success<*>>(
                api.updateStage("p-1", "s-1", UpdateStageRequest(toolsToBring = listOf("Tile cutter")))
            )
            assertIs<ApiResult.Success<*>>(api.claimStage("p-1", "s-1"))
            assertIs<ApiResult.Success<*>>(
                api.assignUsers("p-1", "s-1", AssignUsersRequest(listOf("u-1")))
            )
            assertIs<ApiResult.Success<Unit>>(api.unassignUser("p-1", "s-1", "u-1"))
            assertIs<ApiResult.Success<*>>(api.startStage("p-1", "s-1"))
            assertIs<ApiResult.Success<*>>(api.completeStage("p-1", "s-1", null))
            assertIs<ApiResult.Success<*>>(
                api.completeStage("p-1", "s-1", CompleteStageRequest(completionSummary = "All tiles laid"))
            )

            // Client-side repository guards
            val repo = DefaultProjectsRepository(api)
            val blankClose = assertIs<ApiResult.Failure>(repo.closeProject("p-1", "   "))
            assertEquals(ApiErrorCodes.CLOSURE_REASON_REQUIRED, assertIs<ApiError.Http>(blankClose.error).code)

            val blankStatusClose = assertIs<ApiResult.Failure>(
                repo.changeProjectStatus("p-1", ChangeProjectStatusRequest(ProjectStatus.CLOSED, "  "))
            )
            assertEquals(ApiErrorCodes.CLOSURE_REASON_REQUIRED, assertIs<ApiError.Http>(blankStatusClose.error).code)

            val emptyAssign = assertIs<ApiResult.Failure>(repo.assignUsers("p-1", "s-1", listOf("  ")))
            assertEquals(ApiErrorCodes.VALIDATION_ERROR, assertIs<ApiError.Http>(emptyAssign.error).code)
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun pathSegmentsEncodeSlashesAndRejectDotSegmentsBackslashesAndControlChars() = runTest {
        var capturedPath: String? = null
        val engine = MockEngine { request ->
            capturedPath = request.url.encodedPath
            respondJson(PROJECT_DETAILS_JSON)
        }
        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorProjectsApi(client)
            api.getProjectDetails("../admin/secret")
            assertEquals("/api/v1/projects/..%2Fadmin%2Fsecret", capturedPath)

            // Literal dot-segments, blank IDs, backslashes, and control chars are rejected before HTTP
            assertIs<ApiResult.Failure>(api.getProjectDetails(".."))
            assertIs<ApiResult.Failure>(api.getProjectDetails("."))
            assertIs<ApiResult.Failure>(api.getProjectDetails("   "))
            assertIs<ApiResult.Failure>(api.getProjectDetails("a\\b"))
            assertIs<ApiResult.Failure>(api.getProjectDetails("bad\u0000id"))
            assertFailsWith<IllegalArgumentException> {
                io.ktor.http.URLBuilder().appendValidatedSegments("projects", "..")
            }
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun materialsAndCommentsApiCoversListCreateIdempotencyAndRepositoryValidation() = runTest {
        val capturedHeaders = mutableListOf<String?>()
        val engine = MockEngine { request ->
            capturedHeaders += request.headers[ApiHeaders.IDEMPOTENCY_KEY]
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/material-requests" -> {
                    assertEquals("OPEN", request.url.parameters["status"])
                    assertEquals("0", request.url.parameters["page"])
                    assertEquals("15", request.url.parameters["size"])
                    respondJson("""{"content":[],"page":0,"size":15,"totalElements":0,"totalPages":0}""")
                }
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/material-requests" ->
                    respondJson(
                        """{"id":"m-1","projectId":"p-1","requestedById":"u-1","targetSupervisorId":"u-sup","itemName":"Grout","quantityNote":"2 bags","status":"OPEN","createdAt":"2026-01-01T00:00:00Z"}""",
                        HttpStatusCode.Created
                    )
                request.method == HttpMethod.Patch && path == "/api/v1/projects/p-1/material-requests/m-1/status" ->
                    respondJson(
                        """{"id":"m-1","projectId":"p-1","requestedById":"u-1","targetSupervisorId":"u-sup","itemName":"Grout","quantityNote":"2 bags","status":"PREPARED","createdAt":"2026-01-01T00:00:00Z"}"""
                    )
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/comments" -> {
                    assertEquals("createdAt,asc", request.url.parameters["sort"])
                    respondJson("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")
                }
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/comments" ->
                    respondJson(
                        """{"id":"c-1","projectId":"p-1","authorId":"u-1","content":"Waterproofing done","createdAt":"2026-01-01T00:00:00Z"}""",
                        HttpStatusCode.Created
                    )
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }

        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorMaterialsAndCommentsApi(client)
            val repo = DefaultMaterialsAndCommentsRepository(api)

            assertIs<ApiResult.Success<*>>(
                api.listMaterialRequests("p-1", status = MaterialRequestStatus.OPEN, page = 0, size = 15)
            )
            assertIs<ApiResult.Success<*>>(
                api.createMaterialRequest(
                    projectId = "p-1",
                    request = CreateMaterialRequest(itemName = "Grout", quantityNote = "2 bags"),
                    idempotencyKey = "  idem-mat-1\r\n  "
                )
            )
            assertIs<ApiResult.Success<*>>(
                api.updateMaterialRequestStatus(
                    projectId = "p-1",
                    requestId = "m-1",
                    request = UpdateMaterialRequestStatusRequest(MaterialRequestStatus.PREPARED)
                )
            )
            assertIs<ApiResult.Success<*>>(api.listComments("p-1", sort = "createdAt,asc"))
            assertIs<ApiResult.Success<*>>(
                api.createComment(
                    projectId = "p-1",
                    request = CreateProjectCommentRequest("Waterproofing done"),
                    idempotencyKey = "idem-comment-1"
                )
            )
            assertIs<ApiResult.Success<*>>(
                api.createComment(
                    projectId = "p-1",
                    request = CreateProjectCommentRequest("Follow-up"),
                    idempotencyKey = "   "
                )
            )

            assertEquals(listOf(null, "idem-mat-1", null, null, "idem-comment-1", null), capturedHeaders)

            // Client-side repository blank validation
            val blankMat = assertIs<ApiResult.Failure>(repo.createMaterialRequest("p-1", "   "))
            assertEquals(ApiErrorCodes.VALIDATION_ERROR, assertIs<ApiError.Http>(blankMat.error).code)

            val blankComment = assertIs<ApiResult.Failure>(repo.createComment("p-1", "  "))
            assertEquals(ApiErrorCodes.VALIDATION_ERROR, assertIs<ApiError.Http>(blankComment.error).code)
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun notificationsApiListsAndMarksRead() = runTest {
        val engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/v1/notifications" -> {
                    assertEquals("true", request.url.parameters["unreadOnly"])
                    respondJson(
                        """{"items":[{"id":"n-1","type":"MATERIAL_REQUEST_CREATED","title":"Missing grout","body":"2 bags needed","projectId":"p-1","isRead":false,"createdAt":"2026-01-01T00:00:00Z"}],"unreadCount":3,"page":0,"size":20,"totalElements":3,"totalPages":1}"""
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/notifications/n-1/read" ->
                    respondJson(
                        """{"id":"n-1","type":"MATERIAL_REQUEST_CREATED","title":"Missing grout","body":"2 bags needed","projectId":"p-1","isRead":true,"readAt":"2026-01-01T01:00:00Z","createdAt":"2026-01-01T00:00:00Z"}"""
                    )
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/notifications/read-all" ->
                    respond(content = "", status = HttpStatusCode.NoContent)
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }

        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorNotificationsApi(client)
            val list = assertIs<ApiResult.Success<NotificationListResponse>>(
                api.listNotifications(unreadOnly = true)
            )
            assertEquals(3L, list.data.unreadCount)
            assertEquals(1, list.data.items.size)

            val read = assertIs<ApiResult.Success<NotificationItem>>(api.markAsRead("n-1"))
            assertTrue(read.data.isRead)

            assertIs<ApiResult.Success<Unit>>(api.markAllAsRead())
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun attachmentsApiHandlesListUploadBoundedDownloadAndSanitization() = runTest {
        var downloadAcceptHeader: String? = null
        var uploadContentType: ContentType? = null
        val samplePdfBytes = "%PDF-1.4\nhello".encodeToByteArray()
        val oversizedStream = ByteArray(1024) { 0x41 }

        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/attachments" -> {
                    assertEquals("PLAN_PDF", request.url.parameters["type"])
                    respondJson("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")
                }
                request.method == HttpMethod.Post && path == "/api/v1/projects/p-1/attachments" -> {
                    uploadContentType = request.body.contentType
                    respondJson(
                        """{"id":"att-1","projectId":"p-1","stageId":"s-1","type":"PLAN_PDF","fileName":"plan.pdf","mimeType":"application/pdf","fileSizeBytes":${samplePdfBytes.size},"uploadedById":"u-sup","createdAt":"2026-01-01T00:00:00Z"}""",
                        HttpStatusCode.Created
                    )
                }
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/attachments/att-1/content" -> {
                    downloadAcceptHeader = request.headers[HttpHeaders.Accept]
                    respond(
                        content = samplePdfBytes,
                        status = HttpStatusCode.OK,
                        headers = headersOf(
                            HttpHeaders.ContentType to listOf("application/pdf"),
                            HttpHeaders.ContentDisposition to listOf(
                                "attachment; filename=\"fallback.pdf\"; filename*=UTF-8''plan%20%C5%82azienki.pdf"
                            )
                        )
                    )
                }
                request.method == HttpMethod.Get && path == "/api/v1/projects/p-1/attachments/att-huge/content" ->
                    respond(
                        content = oversizedStream,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType to listOf("application/pdf"))
                    )
                request.method == HttpMethod.Delete && path == "/api/v1/projects/p-1/attachments/att-1" ->
                    respond(content = "", status = HttpStatusCode.NoContent)
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }

        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorAttachmentsApi(client, maxDownloadSizeBytes = 256L)
            val repo = DefaultAttachmentsRepository(api)

            assertIs<ApiResult.Success<*>>(api.listAttachments("p-1", type = AttachmentType.PLAN_PDF))

            // Client-side empty & 15 MB upload guards
            val emptyFailure = assertIs<ApiResult.Failure>(
                repo.uploadAttachment(
                    projectId = "p-1",
                    type = AttachmentType.SITE_PHOTO,
                    payload = AttachmentUploadPayload("empty.jpg", "image/jpeg", ByteArray(0))
                )
            )
            assertEquals(400, assertIs<ApiError.Http>(emptyFailure.error).statusCode)

            val oversizedUpload = assertIs<ApiResult.Failure>(
                repo.uploadAttachment(
                    projectId = "p-1",
                    type = AttachmentType.PLAN_PDF,
                    payload = AttachmentUploadPayload(
                        "huge.pdf",
                        "application/pdf",
                        ByteArray((AttachmentsRepository.MAX_ATTACHMENT_SIZE_BYTES + 1).toInt())
                    )
                )
            )
            assertEquals(ApiErrorCodes.FILE_TOO_LARGE, assertIs<ApiError.Http>(oversizedUpload.error).code)

            // Valid upload
            val uploaded = assertIs<ApiResult.Success<AttachmentItem>>(
                repo.uploadAttachment(
                    projectId = "p-1",
                    type = AttachmentType.PLAN_PDF,
                    payload = AttachmentUploadPayload("plan\"\r\n.pdf", "application/pdf; evil=1", samplePdfBytes),
                    stageId = "s-1"
                )
            )
            assertEquals("att-1", uploaded.data.id)
            assertEquals("multipart", uploadContentType?.contentType)

            // Valid download with RFC 5987 filename decoding and Accept: */*
            val downloaded = assertIs<ApiResult.Success<DownloadedAttachment>>(
                repo.downloadAttachment("p-1", "att-1")
            )
            assertEquals("*/*", downloadAcceptHeader)
            assertEquals("plan łazienki.pdf", downloaded.data.fileName)
            assertEquals("application/pdf", downloaded.data.mimeType)
            assertContentEquals(samplePdfBytes, downloaded.data.bytes)

            // Bounded download cap prevents OOM on oversized responses
            val oversizedDownload = assertIs<ApiResult.Failure>(
                repo.downloadAttachment("p-1", "att-huge")
            )
            val dlError = assertIs<ApiError.Http>(oversizedDownload.error)
            assertEquals(413, dlError.statusCode)
            assertEquals(ApiErrorCodes.FILE_TOO_LARGE, dlError.code)

            // Delete
            assertIs<ApiResult.Success<Unit>>(repo.deleteAttachment("p-1", "att-1"))

            // Content-Disposition traversal & header sanitization unit checks
            assertEquals(
                "evil.sh",
                KtorAttachmentsApi.parseContentDispositionFileName("attachment; filename*=UTF-8''..%2F..%2Fevil.sh")
            )
            assertNull(KtorAttachmentsApi.parseContentDispositionFileName("attachment; filename=\"../../..\""))
            assertEquals(
                "plan;v2.pdf",
                KtorAttachmentsApi.parseContentDispositionFileName("attachment; filename = \"plan;v2.pdf\"")
            )
            assertEquals("image/jpeg", KtorAttachmentsApi.sanitizeMimeType("image/jpeg; charset=utf-8"))
            assertEquals("application/octet-stream", KtorAttachmentsApi.sanitizeMimeType("not a mime type"))
            assertEquals("attachment", KtorAttachmentsApi.sanitizeHeaderFilename("../../.."))
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun usersApiContractsAndSensitiveFieldMaskingWork() = runTest {
        val createReq = CreateUserRequest(
            username = "t.nowak",
            fullName = "Tomasz Nowak",
            email = "tomasz@example.com",
            phone = "+48500111222",
            specialization = "Tiler",
            role = UserRole.WORKER,
            password = "SuperSecretPassword123!"
        )
        val createReqStr = createReq.toString()
        assertFalse(createReqStr.contains("t.nowak"))
        assertFalse(createReqStr.contains("Tomasz Nowak"))
        assertFalse(createReqStr.contains("SuperSecretPassword123!"))
        assertFalse(createReqStr.contains("tomasz@example.com"))
        assertFalse(createReqStr.contains("+48500111222"))

        val updateReq = UpdateUserRequest(
            username = "t.nowak2",
            fullName = "Tomasz N",
            email = "new@example.com",
            phone = "+48500999888"
        )
        val updateReqStr = updateReq.toString()
        assertFalse(updateReqStr.contains("t.nowak2"))
        assertFalse(updateReqStr.contains("Tomasz N"))
        assertFalse(updateReqStr.contains("new@example.com"))
        assertFalse(updateReqStr.contains("+48500999888"))

        val tempResp = ResetPasswordResponse("u-1", "TmpPass!987654")
        assertFalse(tempResp.toString().contains("TmpPass!987654"))

        val createResp = CreateUserResponse(
            user = UserProfile(
                id = "u-1",
                username = "t.nowak",
                fullName = "Tomasz Nowak",
                specialization = "Tiler",
                role = UserRole.WORKER,
                mustChangePassword = true,
                isActive = true
            ),
            temporaryPassword = "GeneratedTempPassword1!"
        )
        assertFalse(createResp.toString().contains("GeneratedTempPassword1!"))

        val userProfileJson =
            """{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":true,"isActive":true}"""
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/api/v1/users" ->
                    respondJson("""{"content":[$userProfileJson],"page":0,"size":20,"totalElements":1,"totalPages":1}""")
                request.method == HttpMethod.Get && path == "/api/v1/users/u-1" ->
                    respondJson(userProfileJson)
                request.method == HttpMethod.Post && path == "/api/v1/users" ->
                    respondJson("""{"user":$userProfileJson,"temporaryPassword":"GeneratedTempPassword1!"}""", HttpStatusCode.Created)
                request.method == HttpMethod.Patch && path == "/api/v1/users/u-1" ->
                    respondJson(userProfileJson)
                request.method == HttpMethod.Post && path == "/api/v1/users/u-1/reset-password" ->
                    respondJson("""{"userId":"u-1","temporaryPassword":"TmpPassword!123"}""")
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val client = HttpClientFactory.create(config = config, engine = engine)
        try {
            val api = KtorUsersApi(client)
            assertIs<ApiResult.Success<*>>(api.listUsers(isActive = true, role = UserRole.WORKER))
            assertIs<ApiResult.Success<UserProfile>>(api.getUserById("u-1"))
            assertIs<ApiResult.Success<CreateUserResponse>>(api.createUser(createReq))
            assertIs<ApiResult.Success<UserProfile>>(api.updateUser("u-1", updateReq))
            val reset = assertIs<ApiResult.Success<ResetPasswordResponse>>(api.resetPassword("u-1"))
            assertEquals("TmpPassword!123", reset.data.temporaryPassword)
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun uuidIdempotencyKeyGeneratorProducesUniqueNonBlankKeys() {
        val first = UuidIdempotencyKeyGenerator.generate()
        val second = UuidIdempotencyKeyGenerator.generate()
        assertEquals(36, first.length)
        assertEquals(36, second.length)
        assertNotEquals(first, second)
        assertNull(KtorAttachmentsApi.parseContentDispositionFileName(null))
        assertEquals(
            "report.pdf",
            KtorAttachmentsApi.parseContentDispositionFileName("attachment; filename=\"report.pdf\"")
        )
    }

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.respondJson(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK
    ) = respond(
        content = body,
        status = status,
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    )

    private companion object {
        const val STAGE_DETAILS_JSON =
            """{"id":"s-1","projectId":"p-1","title":"Main stage","toolsToBring":["Laser level"],"status":"PENDING","sortOrder":1,"assignments":[]}"""
        const val PROJECT_DETAILS_JSON =
            """{"id":"p-1","title":"Bathroom","address":"Main 1","description":"Full renovation","status":"PLANNED","supervisorId":"u-sup","createdById":"u-admin","createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z","stages":[$STAGE_DETAILS_JSON],"counters":{"totalStages":1,"completedStages":0,"activeAssignmentsCount":0}}"""
    }
}
