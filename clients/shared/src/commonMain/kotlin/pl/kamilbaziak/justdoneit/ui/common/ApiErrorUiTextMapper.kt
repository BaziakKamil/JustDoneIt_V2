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
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes

internal const val MAX_RETRY_AFTER_SECONDS = 900L

/**
 * Maps typed [ApiError] values to resource-backed [UiText] messages.
 *
 * Security invariants:
 * - `5xx` responses stay opaque so backend internals are never exposed.
 * - [ErrorContext.LOGIN] always returns a neutral credential failure (even for `USER_INACTIVE` / `401`).
 * - [ErrorContext.FORGOT_PASSWORD] returns a neutral response for all non-429 HTTP errors (anti-enumeration).
 */
fun ApiError.toUiText(context: ErrorContext = ErrorContext.GENERAL): UiText = when (this) {
    is ApiError.Http -> mapHttpErrorToUiText(context)
    is ApiError.Network -> UiText.StringResourceText(Res.string.error_network)
    is ApiError.Serialization -> UiText.StringResourceText(Res.string.error_serialization)
    is ApiError.Unexpected -> UiText.StringResourceText(Res.string.error_unexpected)
}

private fun ApiError.Http.mapHttpErrorToUiText(context: ErrorContext): UiText = when {
    statusCode >= 500 -> UiText.StringResourceText(Res.string.error_server_unavailable)

    statusCode == 429 || code == ApiErrorCodes.TOO_MANY_REQUESTS -> {
        val waitSeconds = retryAfterSeconds?.takeIf { it > 0 }?.coerceAtMost(MAX_RETRY_AFTER_SECONDS)
        if (waitSeconds != null) {
            UiText.StringResourceText(Res.string.error_too_many_requests_wait, listOf(waitSeconds))
        } else {
            UiText.StringResourceText(Res.string.error_too_many_requests)
        }
    }

    context == ErrorContext.LOGIN ->
        UiText.StringResourceText(Res.string.error_login_invalid_credentials)

    context == ErrorContext.FORGOT_PASSWORD ->
        UiText.StringResourceText(Res.string.error_forgot_password_generic)

    code == ApiErrorCodes.USER_INACTIVE ->
        UiText.StringResourceText(Res.string.error_user_inactive)

    code == ApiErrorCodes.PROJECT_CLOSED -> UiText.StringResourceText(Res.string.error_project_closed)
    code == ApiErrorCodes.PRECONDITION_FAILED ->
        UiText.StringResourceText(Res.string.error_precondition_failed)
    code == ApiErrorCodes.COMPANY_USER_LIMIT_EXCEEDED ->
        UiText.StringResourceText(Res.string.error_company_user_limit_exceeded)
    code == ApiErrorCodes.COMPANY_PROJECT_LIMIT_EXCEEDED ->
        UiText.StringResourceText(Res.string.error_company_project_limit_exceeded)
    code == ApiErrorCodes.CLOSURE_REASON_REQUIRED ->
        UiText.StringResourceText(Res.string.error_closure_reason_required)
    code == ApiErrorCodes.INVALID_STATUS_TRANSITION ->
        UiText.StringResourceText(Res.string.error_invalid_status_transition)
    code == ApiErrorCodes.INVALID_STAGE_TRANSITION ->
        UiText.StringResourceText(Res.string.error_invalid_stage_transition)
    code == ApiErrorCodes.STAGE_ALREADY_CLAIMED ->
        UiText.StringResourceText(Res.string.error_stage_already_claimed)
    code == ApiErrorCodes.PROJECT_NOT_IN_POOL ->
        UiText.StringResourceText(Res.string.error_project_not_in_pool)
    code == ApiErrorCodes.STAGE_ALREADY_COMPLETED ->
        UiText.StringResourceText(Res.string.error_stage_already_completed)
    code == ApiErrorCodes.ASSIGNMENT_NOT_FOUND ->
        UiText.StringResourceText(Res.string.error_assignment_not_found)
    code == ApiErrorCodes.USERNAME_ALREADY_EXISTS ->
        UiText.StringResourceText(Res.string.error_username_already_exists)
    code == ApiErrorCodes.EMAIL_ALREADY_EXISTS ->
        UiText.StringResourceText(Res.string.error_email_already_exists)
    code == ApiErrorCodes.PHONE_ALREADY_EXISTS ->
        UiText.StringResourceText(Res.string.error_phone_already_exists)
    code == ApiErrorCodes.SUPERVISOR_CHANGE_FORBIDDEN ->
        UiText.StringResourceText(Res.string.error_supervisor_change_forbidden)
    code == ApiErrorCodes.CANNOT_DEACTIVATE_SELF ->
        UiText.StringResourceText(Res.string.error_cannot_deactivate_self)
    code == ApiErrorCodes.CANNOT_CHANGE_OWN_ROLE ->
        UiText.StringResourceText(Res.string.error_cannot_change_own_role)
    code == ApiErrorCodes.INVALID_RESET_CODE ->
        UiText.StringResourceText(Res.string.error_invalid_reset_code)
    code == ApiErrorCodes.INVALID_CURRENT_PASSWORD ->
        UiText.StringResourceText(Res.string.error_invalid_current_password)
    code == ApiErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT ->
        UiText.StringResourceText(Res.string.error_new_password_same_as_current)
    code == ApiErrorCodes.MATERIAL_REQUEST_NOT_FOUND ->
        UiText.StringResourceText(Res.string.error_material_request_not_found)
    code == ApiErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION ->
        UiText.StringResourceText(Res.string.error_invalid_material_transition)
    code == ApiErrorCodes.ATTACHMENT_NOT_FOUND ->
        UiText.StringResourceText(Res.string.error_attachment_not_found)
    code == ApiErrorCodes.UNSUPPORTED_FILE_TYPE ->
        UiText.StringResourceText(Res.string.error_unsupported_file_type)
    code == ApiErrorCodes.ATTACHMENT_QUOTA_EXCEEDED ->
        UiText.StringResourceText(Res.string.error_attachment_quota_exceeded)
    code == ApiErrorCodes.FILE_TOO_LARGE || statusCode == 413 ->
        UiText.StringResourceText(Res.string.error_file_too_large)
    code == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD ->
        UiText.StringResourceText(Res.string.error_idempotency_conflict)
    code == ApiErrorCodes.PASSWORD_CHANGE_REQUIRED ->
        UiText.StringResourceText(Res.string.error_password_change_required)

    code == ApiErrorCodes.VALIDATION_ERROR -> {
        val message = fieldErrors.values.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: detail?.takeIf { it.isNotBlank() }
        if (message != null) {
            UiText.DynamicText(message)
        } else {
            UiText.StringResourceText(Res.string.error_validation_default)
        }
    }

    statusCode == 401 || code == ApiErrorCodes.UNAUTHORIZED || code == ApiErrorCodes.INVALID_TOKEN ->
        UiText.StringResourceText(Res.string.error_unauthorized)

    statusCode == 403 || code == ApiErrorCodes.FORBIDDEN ->
        UiText.StringResourceText(Res.string.error_forbidden)

    statusCode == 404 || code == ApiErrorCodes.NOT_FOUND ->
        UiText.StringResourceText(Res.string.error_not_found)

    else -> {
        val safeDetail = detail?.takeIf { it.isNotBlank() }
        if (safeDetail != null) {
            UiText.DynamicText(safeDetail)
        } else {
            UiText.StringResourceText(Res.string.error_http_generic, listOf(statusCode))
        }
    }
}
