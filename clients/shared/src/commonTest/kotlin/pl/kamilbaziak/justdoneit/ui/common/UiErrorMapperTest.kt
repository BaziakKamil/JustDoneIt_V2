/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.error_assignment_not_found
import justdoneit.shared.generated.resources.error_attachment_not_found
import justdoneit.shared.generated.resources.error_attachment_quota_exceeded
import justdoneit.shared.generated.resources.error_cannot_change_own_role
import justdoneit.shared.generated.resources.error_cannot_deactivate_self
import justdoneit.shared.generated.resources.error_closure_reason_required
import justdoneit.shared.generated.resources.error_company_project_limit_exceeded
import justdoneit.shared.generated.resources.error_company_user_limit_exceeded
import justdoneit.shared.generated.resources.error_email_already_exists
import justdoneit.shared.generated.resources.error_file_too_large
import justdoneit.shared.generated.resources.error_forbidden
import justdoneit.shared.generated.resources.error_forgot_password_generic
import justdoneit.shared.generated.resources.error_http_generic
import justdoneit.shared.generated.resources.error_idempotency_conflict
import justdoneit.shared.generated.resources.error_invalid_current_password
import justdoneit.shared.generated.resources.error_invalid_material_transition
import justdoneit.shared.generated.resources.error_invalid_reset_code
import justdoneit.shared.generated.resources.error_invalid_stage_transition
import justdoneit.shared.generated.resources.error_invalid_status_transition
import justdoneit.shared.generated.resources.error_login_invalid_credentials
import justdoneit.shared.generated.resources.error_material_request_not_found
import justdoneit.shared.generated.resources.error_network
import justdoneit.shared.generated.resources.error_new_password_same_as_current
import justdoneit.shared.generated.resources.error_not_found
import justdoneit.shared.generated.resources.error_password_change_required
import justdoneit.shared.generated.resources.error_phone_already_exists
import justdoneit.shared.generated.resources.error_precondition_failed
import justdoneit.shared.generated.resources.error_project_closed
import justdoneit.shared.generated.resources.error_project_not_in_pool
import justdoneit.shared.generated.resources.error_serialization
import justdoneit.shared.generated.resources.error_server_unavailable
import justdoneit.shared.generated.resources.error_stage_already_claimed
import justdoneit.shared.generated.resources.error_stage_already_completed
import justdoneit.shared.generated.resources.error_supervisor_change_forbidden
import justdoneit.shared.generated.resources.error_too_many_requests
import justdoneit.shared.generated.resources.error_too_many_requests_wait
import justdoneit.shared.generated.resources.error_unauthorized
import justdoneit.shared.generated.resources.error_unexpected
import justdoneit.shared.generated.resources.error_unsupported_file_type
import justdoneit.shared.generated.resources.error_user_inactive
import justdoneit.shared.generated.resources.error_username_already_exists
import justdoneit.shared.generated.resources.error_validation_default
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes

class UiErrorMapperTest {

    @Test
    fun mapsLogin401AndNon401UserInactiveToNeutralResource() {
        val invalidCreds = ApiError.Http(
            statusCode = 401,
            code = ApiErrorCodes.INVALID_CREDENTIALS,
            title = "Unauthorized",
            detail = "Invalid credentials"
        )
        assertEquals(
            Res.string.error_login_invalid_credentials,
            assertIs<UiText.StringResourceText>(invalidCreds.toUiText(ErrorContext.LOGIN)).resource
        )

        // During login, USER_INACTIVE must stay neutral to avoid account enumeration.
        val inactiveOnLogin = ApiError.Http(403, ApiErrorCodes.USER_INACTIVE, null, "Account disabled")
        assertEquals(
            Res.string.error_login_invalid_credentials,
            assertIs<UiText.StringResourceText>(inactiveOnLogin.toUiText(ErrorContext.LOGIN)).resource
        )

        val inactiveElsewhere = ApiError.Http(401, ApiErrorCodes.USER_INACTIVE, null, null)
        assertEquals(
            Res.string.error_user_inactive,
            assertIs<UiText.StringResourceText>(inactiveElsewhere.toUiText(ErrorContext.GENERAL)).resource
        )
    }

    @Test
    fun maps5xxAndForgotPasswordErrorsWithoutLeakingServerDetails() {
        val serverError = ApiError.Http(502, null, "Bad Gateway", "upstream nginx 10.0.0.1 failed")
        assertEquals(
            Res.string.error_server_unavailable,
            assertIs<UiText.StringResourceText>(serverError.toUiText(ErrorContext.GENERAL)).resource
        )

        val forgotError = ApiError.Http(400, null, "Bad Request", "Internal detail")
        assertEquals(
            Res.string.error_forgot_password_generic,
            assertIs<UiText.StringResourceText>(forgotError.toUiText(ErrorContext.FORGOT_PASSWORD)).resource
        )

        assertEquals(
            Res.string.error_precondition_failed,
            assertIs<UiText.StringResourceText>(
                ApiError.Http(412, ApiErrorCodes.PRECONDITION_FAILED, null, null).toUiText()
            ).resource
        )
        assertEquals(
            Res.string.error_company_user_limit_exceeded,
            assertIs<UiText.StringResourceText>(
                ApiError.Http(409, ApiErrorCodes.COMPANY_USER_LIMIT_EXCEEDED, null, null).toUiText()
            ).resource
        )
        assertEquals(
            Res.string.error_company_project_limit_exceeded,
            assertIs<UiText.StringResourceText>(
                ApiError.Http(409, ApiErrorCodes.COMPANY_PROJECT_LIMIT_EXCEEDED, null, null).toUiText()
            ).resource
        )
    }

    @Test
    fun mapsRateLimit429WithClampingAndNonPositiveRetryAfter() {
        val errorWithRetry = ApiError.Http(429, ApiErrorCodes.TOO_MANY_REQUESTS, null, null, retryAfterSeconds = 45L)
        val mappedWithRetry = assertIs<UiText.StringResourceText>(errorWithRetry.toUiText(ErrorContext.LOGIN))
        assertEquals(Res.string.error_too_many_requests_wait, mappedWithRetry.resource)
        assertEquals(listOf<Any>(45L), mappedWithRetry.formatArgs)

        val hugeRetry = ApiError.Http(429, ApiErrorCodes.TOO_MANY_REQUESTS, null, null, retryAfterSeconds = 999_999L)
        val mappedHuge = assertIs<UiText.StringResourceText>(hugeRetry.toUiText(ErrorContext.LOGIN))
        assertEquals(listOf<Any>(MAX_RETRY_AFTER_SECONDS), mappedHuge.formatArgs)

        val zeroRetry = ApiError.Http(429, ApiErrorCodes.TOO_MANY_REQUESTS, null, null, retryAfterSeconds = 0L)
        assertEquals(
            Res.string.error_too_many_requests,
            assertIs<UiText.StringResourceText>(zeroRetry.toUiText(ErrorContext.LOGIN)).resource
        )

        val errorNoRetry = ApiError.Http(429, ApiErrorCodes.TOO_MANY_REQUESTS, null, null, retryAfterSeconds = null)
        assertEquals(
            Res.string.error_too_many_requests,
            assertIs<UiText.StringResourceText>(errorNoRetry.toUiText(ErrorContext.LOGIN)).resource
        )
    }

    @Test
    fun mapsAllDomainCodesAndHttpFallbacks() {
        val cases = listOf(
            ApiError.Http(409, ApiErrorCodes.PROJECT_CLOSED, null, null) to Res.string.error_project_closed,
            ApiError.Http(400, ApiErrorCodes.CLOSURE_REASON_REQUIRED, null, null) to
                Res.string.error_closure_reason_required,
            ApiError.Http(409, ApiErrorCodes.INVALID_STATUS_TRANSITION, null, null) to
                Res.string.error_invalid_status_transition,
            ApiError.Http(409, ApiErrorCodes.INVALID_STAGE_TRANSITION, null, null) to
                Res.string.error_invalid_stage_transition,
            ApiError.Http(409, ApiErrorCodes.STAGE_ALREADY_CLAIMED, null, null) to
                Res.string.error_stage_already_claimed,
            ApiError.Http(409, ApiErrorCodes.PROJECT_NOT_IN_POOL, null, null) to
                Res.string.error_project_not_in_pool,
            ApiError.Http(409, ApiErrorCodes.STAGE_ALREADY_COMPLETED, null, null) to
                Res.string.error_stage_already_completed,
            ApiError.Http(404, ApiErrorCodes.ASSIGNMENT_NOT_FOUND, null, null) to
                Res.string.error_assignment_not_found,
            ApiError.Http(409, ApiErrorCodes.USERNAME_ALREADY_EXISTS, null, null) to
                Res.string.error_username_already_exists,
            ApiError.Http(409, ApiErrorCodes.EMAIL_ALREADY_EXISTS, null, null) to
                Res.string.error_email_already_exists,
            ApiError.Http(409, ApiErrorCodes.PHONE_ALREADY_EXISTS, null, null) to
                Res.string.error_phone_already_exists,
            ApiError.Http(403, ApiErrorCodes.SUPERVISOR_CHANGE_FORBIDDEN, null, null) to
                Res.string.error_supervisor_change_forbidden,
            ApiError.Http(409, ApiErrorCodes.CANNOT_DEACTIVATE_SELF, null, null) to
                Res.string.error_cannot_deactivate_self,
            ApiError.Http(409, ApiErrorCodes.CANNOT_CHANGE_OWN_ROLE, null, null) to
                Res.string.error_cannot_change_own_role,
            ApiError.Http(400, ApiErrorCodes.INVALID_RESET_CODE, null, null) to Res.string.error_invalid_reset_code,
            ApiError.Http(400, ApiErrorCodes.INVALID_CURRENT_PASSWORD, null, null) to
                Res.string.error_invalid_current_password,
            ApiError.Http(400, ApiErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT, null, null) to
                Res.string.error_new_password_same_as_current,
            ApiError.Http(404, ApiErrorCodes.MATERIAL_REQUEST_NOT_FOUND, null, null) to
                Res.string.error_material_request_not_found,
            ApiError.Http(409, ApiErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION, null, null) to
                Res.string.error_invalid_material_transition,
            ApiError.Http(404, ApiErrorCodes.ATTACHMENT_NOT_FOUND, null, null) to
                Res.string.error_attachment_not_found,
            ApiError.Http(415, ApiErrorCodes.UNSUPPORTED_FILE_TYPE, null, null) to
                Res.string.error_unsupported_file_type,
            ApiError.Http(409, ApiErrorCodes.ATTACHMENT_QUOTA_EXCEEDED, null, null) to
                Res.string.error_attachment_quota_exceeded,
            ApiError.Http(413, null, null, null) to Res.string.error_file_too_large,
            ApiError.Http(409, ApiErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD, null, null) to
                Res.string.error_idempotency_conflict,
            ApiError.Http(403, ApiErrorCodes.PASSWORD_CHANGE_REQUIRED, null, null) to
                Res.string.error_password_change_required,
            ApiError.Http(401, ApiErrorCodes.INVALID_TOKEN, null, null) to Res.string.error_unauthorized,
            ApiError.Http(403, null, null, null) to Res.string.error_forbidden,
            ApiError.Http(404, null, null, null) to Res.string.error_not_found
        )
        for ((error, expectedResource) in cases) {
            assertEquals(
                expectedResource,
                assertIs<UiText.StringResourceText>(error.toUiText()).resource,
                "Unexpected resource for $error"
            )
        }

        val validationWithBlankField = ApiError.Http(
            statusCode = 400,
            code = ApiErrorCodes.VALIDATION_ERROR,
            title = "Bad Request",
            detail = "Szczegół z serwera",
            fieldErrors = mapOf("field" to "   ")
        )
        assertEquals("Szczegół z serwera", assertIs<UiText.DynamicText>(validationWithBlankField.toUiText()).value)

        val validationNoField = ApiError.Http(400, ApiErrorCodes.VALIDATION_ERROR, "Bad Request", null)
        assertEquals(
            Res.string.error_validation_default,
            assertIs<UiText.StringResourceText>(validationNoField.toUiText()).resource
        )

        val unknownWithDetail = ApiError.Http(418, null, "Teapot", "Własny opis błędu")
        assertEquals("Własny opis błędu", assertIs<UiText.DynamicText>(unknownWithDetail.toUiText()).value)

        val unknownBlankDetail = ApiError.Http(418, null, "Teapot", "  ")
        val mappedUnknown = assertIs<UiText.StringResourceText>(unknownBlankDetail.toUiText())
        assertEquals(Res.string.error_http_generic, mappedUnknown.resource)
        assertEquals(listOf<Any>(418), mappedUnknown.formatArgs)
    }

    @Test
    fun mapsNetworkSerializationAndUnexpectedErrorsWithoutLeakingDetails() {
        assertEquals(
            Res.string.error_network,
            assertIs<UiText.StringResourceText>(ApiError.Network("timeout").toUiText()).resource
        )
        assertEquals(
            Res.string.error_serialization,
            assertIs<UiText.StringResourceText>(ApiError.Serialization("json").toUiText()).resource
        )
        assertEquals(
            Res.string.error_unexpected,
            assertIs<UiText.StringResourceText>(ApiError.Unexpected("boom").toUiText()).resource
        )
    }
}
