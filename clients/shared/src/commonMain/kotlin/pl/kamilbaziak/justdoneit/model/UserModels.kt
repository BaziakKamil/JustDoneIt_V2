/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class CreateUserRequest(
    val username: String,
    val fullName: String,
    val email: String? = null,
    val phone: String? = null,
    val specialization: String,
    val role: UserRole,
    val password: String? = null
) {
    override fun toString(): String =
        "CreateUserRequest(username=***, fullName=***, email=***, phone=***, specialization=$specialization, role=$role, password=***)"
}

@Serializable
data class CreateUserResponse(
    val user: UserProfile,
    val temporaryPassword: String? = null
) {
    override fun toString(): String =
        "CreateUserResponse(user=$user, temporaryPassword=***)"
}

@Serializable
data class UpdateUserRequest(
    val username: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val clearEmail: Boolean = false,
    val phone: String? = null,
    val clearPhone: Boolean = false,
    val specialization: String? = null,
    val role: UserRole? = null,
    val isActive: Boolean? = null
) {
    override fun toString(): String =
        "UpdateUserRequest(username=***, fullName=***, email=***, clearEmail=$clearEmail, phone=***, clearPhone=$clearPhone, specialization=$specialization, role=$role, isActive=$isActive)"
}

@Serializable
data class ResetPasswordResponse(
    val userId: String,
    val temporaryPassword: String
) {
    override fun toString(): String =
        "ResetPasswordResponse(userId=$userId, temporaryPassword=***)"
}
