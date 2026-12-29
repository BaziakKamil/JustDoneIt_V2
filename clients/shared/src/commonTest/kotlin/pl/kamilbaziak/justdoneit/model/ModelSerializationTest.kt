/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import pl.kamilbaziak.justdoneit.network.DefaultApiJson

class ModelSerializationTest {

    @Test
    fun deserializesAuthSessionResponseWithUsernameAndOptionalContacts() {
        val rawJson = """
            {
              "accessToken": "secret-access-token",
              "refreshToken": "secret-refresh-token",
              "expiresInSeconds": 900,
              "futureField": "ignored",
              "user": {
                "id": "550e8400-e29b-41d4-a716-446655440000",
                "username": "j.kowalski",
                "fullName": "Jan Kowalski",
                "email": "jan@justdoneit.pl",
                "phone": "+48500100200",
                "specialization": "Glazurnik",
                "role": "WORKER",
                "mustChangePassword": true,
                "isActive": true,
                "unknownNested": 123
              }
            }
        """.trimIndent()

        val parsed = DefaultApiJson.decodeFromString<AuthSessionResponse>(rawJson)

        assertEquals("secret-access-token", parsed.accessToken)
        assertEquals("secret-refresh-token", parsed.refreshToken)
        assertEquals(900L, parsed.expiresInSeconds)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", parsed.user.id)
        assertEquals("j.kowalski", parsed.user.username)
        assertEquals("jan@justdoneit.pl", parsed.user.email)
        assertEquals("+48500100200", parsed.user.phone)
        assertEquals(UserRole.WORKER, parsed.user.role)
        assertEquals(true, parsed.user.mustChangePassword)
        assertEquals(
            AuthTokens("secret-access-token", "secret-refresh-token", 900L),
            parsed.toAuthTokens()
        )
    }

    @Test
    fun deserializesUserProfileWhenOptionalEmailAndPhoneAreOmittedOrNull() {
        val rawJson = """
            {
              "id": "550e8400-e29b-41d4-a716-446655440001",
              "username": "m.bez_kontaktu",
              "fullName": "Marek Bez Kontaktu",
              "email": null,
              "specialization": "Malarz",
              "role": "WORKER",
              "mustChangePassword": false,
              "isActive": true
            }
        """.trimIndent()

        val parsed = DefaultApiJson.decodeFromString<UserProfile>(rawJson)

        assertEquals("m.bez_kontaktu", parsed.username)
        assertNull(parsed.email)
        assertNull(parsed.phone)
        assertNull(parsed.companyId)
        assertNull(parsed.companySlug)
        assertNull(parsed.companyName)
    }

    @Test
    fun deserializesSuperAdminAndCompanyFieldsAndEncodesCompanySlugOnlyWhenProvided() {
        val superAdminJson = """
            {
              "id": "sa-1",
              "username": "superadmin",
              "fullName": "Platform Admin",
              "specialization": "platform",
              "role": "SUPER_ADMIN",
              "mustChangePassword": false,
              "isActive": true
            }
        """.trimIndent()
        val superAdmin = DefaultApiJson.decodeFromString<UserProfile>(superAdminJson)
        assertEquals(UserRole.SUPER_ADMIN, superAdmin.role)
        assertNull(superAdmin.companyId)

        val tenantJson = """
            {
              "id": "u-1",
              "username": "t.nowak",
              "fullName": "Tomasz Nowak",
              "specialization": "Tiler",
              "role": "WORKER",
              "mustChangePassword": false,
              "isActive": true,
              "companyId": "company-uuid-2",
              "companySlug": "budmax",
              "companyName": "BudMax Remonty"
            }
        """.trimIndent()
        val tenantUser = DefaultApiJson.decodeFromString<UserProfile>(tenantJson)
        assertEquals("company-uuid-2", tenantUser.companyId)
        assertEquals("budmax", tenantUser.companySlug)
        assertEquals("BudMax Remonty", tenantUser.companyName)
        assertFalse(tenantUser.toString().contains("budmax"))
        assertFalse(tenantUser.toString().contains("BudMax Remonty"))

        val withSlug = DefaultApiJson.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(username = "t.nowak", password = "pw", companySlug = "budmax")
        )
        assertEquals("""{"username":"t.nowak","password":"pw","companySlug":"budmax"}""", withSlug)

        val withoutSlug = DefaultApiJson.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(username = "superadmin", password = "pw", companySlug = null)
        )
        assertEquals("""{"username":"superadmin","password":"pw"}""", withoutSlug)
    }

    @Test
    fun masksSecretsAndPiiInToString() {
        val tokens = AuthTokens(
            accessToken = "super-secret-jwt",
            refreshToken = "super-secret-refresh",
            expiresInSeconds = 900L
        )
        val user = UserProfile(
            id = "user-1",
            username = "a.nowak",
            fullName = "Anna Nowak",
            email = "anna@justdoneit.pl",
            phone = "+48500200300",
            specialization = "Brygadzista",
            role = UserRole.SUPERVISOR,
            mustChangePassword = false,
            isActive = true
        )
        val session = AuthSessionResponse(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            expiresInSeconds = tokens.expiresInSeconds,
            user = user
        )

        assertFalse(tokens.toString().contains("super-secret-jwt"))
        assertFalse(tokens.toString().contains("super-secret-refresh"))
        assertFalse(session.toString().contains("super-secret-jwt"))
        assertFalse(session.toString().contains("super-secret-refresh"))
        assertFalse(user.toString().contains("a.nowak"))
        assertFalse(user.toString().contains("anna@justdoneit.pl"))
        assertFalse(user.toString().contains("+48500200300"))
        assertFalse(user.toString().contains("Anna Nowak"))

        val loginStr = LoginRequest("a.nowak", "SecretPass123!", companySlug = "budmax").toString()
        assertFalse(loginStr.contains("a.nowak"))
        assertFalse(loginStr.contains("SecretPass123!"))
        assertFalse(loginStr.contains("budmax"))

        val forgotStr = ForgotPasswordRequest("anna@justdoneit.pl", companySlug = "budmax").toString()
        assertFalse(forgotStr.contains("anna@justdoneit.pl"))
        assertFalse(forgotStr.contains("budmax"))

        val confirmStr = ConfirmPasswordResetRequest(
            identifier = "anna@justdoneit.pl",
            code = "AB2C-DEF3",
            newPassword = "NewPassword123!",
            companySlug = "budmax"
        ).toString()
        assertFalse(confirmStr.contains("anna@justdoneit.pl"))
        assertFalse(confirmStr.contains("AB2C-DEF3"))
        assertFalse(confirmStr.contains("NewPassword123!"))
        assertFalse(confirmStr.contains("budmax"))

        assertFalse(RefreshRequest("secret-rt").toString().contains("secret-rt"))
        assertFalse(LogoutRequest("secret-rt").toString().contains("secret-rt"))

        val changeStr = ChangePasswordRequest("OldPass123!", "NewPass456!").toString()
        assertFalse(changeStr.contains("OldPass123!"))
        assertFalse(changeStr.contains("NewPass456!"))

        assertFalse(ForgotPasswordRequest("anna@justdoneit.pl").toString().contains("anna@justdoneit.pl"))

        val confirmWithoutSlugStr = ConfirmPasswordResetRequest("anna@justdoneit.pl", "A7K9-M2P4", "NewPass456!").toString()
        assertFalse(confirmWithoutSlugStr.contains("anna@justdoneit.pl"))
        assertFalse(confirmWithoutSlugStr.contains("A7K9-M2P4"))
        assertFalse(confirmWithoutSlugStr.contains("NewPass456!"))
    }

    @Test
    fun roundTripsPageResponseAllAuthDtosAndDomainEnums() {
        val page = PageResponse(
            content = listOf(
                UserProfile(
                    id = "user-1",
                    username = "p.zielinski",
                    fullName = "Piotr Zielinski",
                    email = "piotr@justdoneit.pl",
                    phone = "+48600700800",
                    specialization = "Elektryk",
                    role = UserRole.ADMIN,
                    mustChangePassword = false,
                    isActive = true
                )
            ),
            page = 0,
            size = 20,
            totalElements = 1L,
            totalPages = 1
        )

        assertEquals(page, DefaultApiJson.decodeFromString<PageResponse<UserProfile>>(DefaultApiJson.encodeToString(page)))

        val loginReq = LoginRequest("p.zielinski", "StrongPassword123!")
        assertEquals(loginReq, DefaultApiJson.decodeFromString<LoginRequest>(DefaultApiJson.encodeToString(loginReq)))

        val refreshReq = RefreshRequest("rt-123")
        assertEquals(refreshReq, DefaultApiJson.decodeFromString<RefreshRequest>(DefaultApiJson.encodeToString(refreshReq)))

        val logoutReq = LogoutRequest("rt-123")
        assertEquals(logoutReq, DefaultApiJson.decodeFromString<LogoutRequest>(DefaultApiJson.encodeToString(logoutReq)))

        val changeReq = ChangePasswordRequest("OldPass123!", "NewPass456!")
        assertEquals(changeReq, DefaultApiJson.decodeFromString<ChangePasswordRequest>(DefaultApiJson.encodeToString(changeReq)))

        val forgotReq = ForgotPasswordRequest("piotr@justdoneit.pl")
        assertEquals(forgotReq, DefaultApiJson.decodeFromString<ForgotPasswordRequest>(DefaultApiJson.encodeToString(forgotReq)))

        val confirmReq = ConfirmPasswordResetRequest("piotr@justdoneit.pl", "A7K9-M2P4", "RecoveredPass1!")
        assertEquals(confirmReq, DefaultApiJson.decodeFromString<ConfirmPasswordResetRequest>(DefaultApiJson.encodeToString(confirmReq)))

        assertEquals(
            ForgotPasswordResponse("Accepted"),
            DefaultApiJson.decodeFromString<ForgotPasswordResponse>("""{"message":"Accepted"}""")
        )
        assertEquals(ProjectStatus.CLOSED, DefaultApiJson.decodeFromString("\"CLOSED\""))
        assertEquals(ProjectView.POOL, DefaultApiJson.decodeFromString("\"POOL\""))
        assertEquals(StageStatus.IN_PROGRESS, DefaultApiJson.decodeFromString("\"IN_PROGRESS\""))
        assertEquals(AssignmentSource.SELF_CLAIMED, DefaultApiJson.decodeFromString("\"SELF_CLAIMED\""))
        assertEquals(MaterialRequestStatus.PREPARED, DefaultApiJson.decodeFromString("\"PREPARED\""))
        assertEquals(AttachmentType.PLAN_PDF, DefaultApiJson.decodeFromString("\"PLAN_PDF\""))
        assertEquals(NotificationType.PROJECT_CLOSED, DefaultApiJson.decodeFromString("\"PROJECT_CLOSED\""))
    }

    @Test
    fun encodesExplicitClearingFlagsAndEmptyOverridesWithEncodeDefaultsFalse() {
        assertEquals("{}", DefaultApiJson.encodeToString(UpdateUserRequest()))
        assertEquals(
            """{"clearEmail":true,"clearPhone":true}""",
            DefaultApiJson.encodeToString(UpdateUserRequest(clearEmail = true, clearPhone = true))
        )
        assertEquals("{}", DefaultApiJson.encodeToString(UpdateProjectRequest()))
        assertEquals(
            """{"clearStartDate":true,"clearPlannedEndDate":true}""",
            DefaultApiJson.encodeToString(
                UpdateProjectRequest(clearStartDate = true, clearPlannedEndDate = true)
            )
        )
        assertEquals("{}", DefaultApiJson.encodeToString(UpdateStageRequest()))
        assertEquals(
            """{"description":"","toolsToBring":[]}""",
            DefaultApiJson.encodeToString(UpdateStageRequest(description = "", toolsToBring = emptyList()))
        )
    }
}
