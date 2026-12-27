package pl.kamilbaziak.justdoneit.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import pl.kamilbaziak.justdoneit.network.DefaultApiJson

class ModelSerializationTest {

    @Test
    fun deserializesAuthSessionResponseAndIgnoresUnknownFields() {
        val rawJson = """
            {
              "accessToken": "secret-access-token",
              "refreshToken": "secret-refresh-token",
              "expiresInSeconds": 900,
              "futureField": "ignored",
              "user": {
                "id": "550e8400-e29b-41d4-a716-446655440000",
                "fullName": "Jan Kowalski",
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
        assertEquals(UserRole.WORKER, parsed.user.role)
        assertEquals(true, parsed.user.mustChangePassword)
        assertEquals(
            AuthTokens("secret-access-token", "secret-refresh-token", 900L),
            parsed.toAuthTokens()
        )
    }

    @Test
    fun masksTokensInToString() {
        val tokens = AuthTokens(
            accessToken = "super-secret-jwt",
            refreshToken = "super-secret-refresh",
            expiresInSeconds = 900L
        )
        val session = AuthSessionResponse(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            expiresInSeconds = tokens.expiresInSeconds,
            user = UserProfile(
                id = "user-1",
                fullName = "Anna Nowak",
                phone = "+48500200300",
                specialization = "Brygadzista",
                role = UserRole.SUPERVISOR,
                mustChangePassword = false,
                isActive = true
            )
        )

        assertFalse(tokens.toString().contains("super-secret-jwt"))
        assertFalse(tokens.toString().contains("super-secret-refresh"))
        assertFalse(session.toString().contains("super-secret-jwt"))
        assertFalse(session.toString().contains("super-secret-refresh"))
        assertFalse(session.user.toString().contains("+48500200300"))
        assertFalse(session.user.toString().contains("Anna Nowak"))
    }

    @Test
    fun roundTripsPageResponseAndDomainEnums() {
        val page = PageResponse(
            content = listOf(
                UserProfile(
                    id = "user-1",
                    fullName = "Piotr Zielinski",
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

        val encoded = DefaultApiJson.encodeToString(page)
        val decoded = DefaultApiJson.decodeFromString<PageResponse<UserProfile>>(encoded)

        assertEquals(page, decoded)
        assertEquals(ProjectStatus.CLOSED, DefaultApiJson.decodeFromString("\"CLOSED\""))
        assertEquals(ProjectView.POOL, DefaultApiJson.decodeFromString("\"POOL\""))
        assertEquals(StageStatus.IN_PROGRESS, DefaultApiJson.decodeFromString("\"IN_PROGRESS\""))
        assertEquals(AssignmentSource.SELF_CLAIMED, DefaultApiJson.decodeFromString("\"SELF_CLAIMED\""))
        assertEquals(MaterialRequestStatus.PREPARED, DefaultApiJson.decodeFromString("\"PREPARED\""))
        assertEquals(AttachmentType.PLAN_PDF, DefaultApiJson.decodeFromString("\"PLAN_PDF\""))
        assertEquals(NotificationType.PROJECT_CLOSED, DefaultApiJson.decodeFromString("\"PROJECT_CLOSED\""))
    }
}
