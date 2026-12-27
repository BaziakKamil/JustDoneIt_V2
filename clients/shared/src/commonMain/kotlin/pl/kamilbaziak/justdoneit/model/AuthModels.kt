package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val fullName: String,
    val phone: String,
    val specialization: String,
    val role: UserRole,
    val mustChangePassword: Boolean,
    val isActive: Boolean
) {
    override fun toString(): String =
        "UserProfile(id=$id, role=$role, mustChangePassword=$mustChangePassword, isActive=$isActive)"
}

@Serializable
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
) {
    override fun toString(): String =
        "AuthTokens(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds)"
}

@Serializable
data class AuthSessionResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfile
) {
    fun toAuthTokens(): AuthTokens = AuthTokens(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresInSeconds = expiresInSeconds
    )

    override fun toString(): String =
        "AuthSessionResponse(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds, userId=${user.id})"
}
