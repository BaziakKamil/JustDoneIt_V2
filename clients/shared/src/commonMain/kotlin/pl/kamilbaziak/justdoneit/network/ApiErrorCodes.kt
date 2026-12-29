/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

/**
 * Canonical RFC 9457 `ProblemDetail.code` constants matching the Spring Boot `/api/v1` backend 1:1
 * (across `ErrorCodes`, `AuthErrorCodes`, `CompanyErrorCodes`, `UserErrorCodes`, `ProjectErrorCodes`,
 * `MaterialRequestErrorCodes`, `AttachmentErrorCodes`, and `NotificationErrorCodes`).
 */
object ApiErrorCodes {
    // Shared / HTTP (ErrorCodes)
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val FORBIDDEN = "FORBIDDEN"
    const val NOT_FOUND = "NOT_FOUND"
    const val CONFLICT = "CONFLICT"
    const val VALIDATION_ERROR = "VALIDATION_ERROR"
    const val MALFORMED_REQUEST = "MALFORMED_REQUEST"
    const val METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED"
    const val UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE"
    const val FILE_TOO_LARGE = "FILE_TOO_LARGE"
    const val TOO_MANY_REQUESTS = "TOO_MANY_REQUESTS"
    const val PRECONDITION_FAILED = "PRECONDITION_FAILED"
    const val IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD =
        "IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"

    // Companies (CompanyErrorCodes)
    const val COMPANY_NOT_FOUND = "COMPANY_NOT_FOUND"
    const val COMPANY_SLUG_ALREADY_EXISTS = "COMPANY_SLUG_ALREADY_EXISTS"
    const val COMPANY_USER_LIMIT_EXCEEDED = "COMPANY_USER_LIMIT_EXCEEDED"
    const val COMPANY_PROJECT_LIMIT_EXCEEDED = "COMPANY_PROJECT_LIMIT_EXCEEDED"

    // Auth (AuthErrorCodes)
    const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    const val INVALID_TOKEN = "INVALID_TOKEN"
    const val INVALID_CURRENT_PASSWORD = "INVALID_CURRENT_PASSWORD"
    const val NEW_PASSWORD_SAME_AS_CURRENT = "NEW_PASSWORD_SAME_AS_CURRENT"
    const val PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED"
    const val INVALID_RESET_CODE = "INVALID_RESET_CODE"

    // Users (UserErrorCodes)
    const val USERNAME_ALREADY_EXISTS = "USERNAME_ALREADY_EXISTS"
    const val EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS"
    const val PHONE_ALREADY_EXISTS = "PHONE_ALREADY_EXISTS"
    const val CANNOT_DEACTIVATE_SELF = "CANNOT_DEACTIVATE_SELF"
    const val CANNOT_CHANGE_OWN_ROLE = "CANNOT_CHANGE_OWN_ROLE"
    const val USER_INACTIVE = "USER_INACTIVE"

    // Projects & Stages (ProjectErrorCodes)
    const val PROJECT_CLOSED = "PROJECT_CLOSED"
    const val PROJECT_NOT_IN_POOL = "PROJECT_NOT_IN_POOL"
    const val CLOSURE_REASON_REQUIRED = "CLOSURE_REASON_REQUIRED"
    const val INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION"
    const val INVALID_STAGE_TRANSITION = "INVALID_STAGE_TRANSITION"
    const val SUPERVISOR_CHANGE_FORBIDDEN = "SUPERVISOR_CHANGE_FORBIDDEN"
    const val STAGE_NOT_FOUND = "STAGE_NOT_FOUND"
    const val STAGE_ALREADY_CLAIMED = "STAGE_ALREADY_CLAIMED"
    const val STAGE_ALREADY_COMPLETED = "STAGE_ALREADY_COMPLETED"
    const val ASSIGNMENT_NOT_FOUND = "ASSIGNMENT_NOT_FOUND"

    // Material Requests (MaterialRequestErrorCodes)
    const val MATERIAL_REQUEST_NOT_FOUND = "MATERIAL_REQUEST_NOT_FOUND"
    const val INVALID_MATERIAL_REQUEST_TRANSITION = "INVALID_MATERIAL_REQUEST_TRANSITION"

    // Attachments (AttachmentErrorCodes)
    const val ATTACHMENT_NOT_FOUND = "ATTACHMENT_NOT_FOUND"
    const val UNSUPPORTED_FILE_TYPE = "UNSUPPORTED_FILE_TYPE"
    const val ATTACHMENT_QUOTA_EXCEEDED = "ATTACHMENT_QUOTA_EXCEEDED"

    // Notifications (NotificationErrorCodes)
    const val NOTIFICATION_NOT_FOUND = "NOTIFICATION_NOT_FOUND"
}
