package pl.justdoneit.user

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.bootstrap-super-admin")
data class BootstrapSuperAdminProperties(
    val username: String = "",
    val password: String = "",
    val fullName: String = "Platform Super Admin",
    val email: String = "",
    val phone: String = "",
    val specialization: String = "platform",
    val requirePasswordChange: Boolean = true
) {
    init {
        require(username.isBlank() == password.isBlank()) {
            "Both app.bootstrap-super-admin.username and app.bootstrap-super-admin.password must be set together"
        }
    }

    val isConfigured: Boolean
        get() = username.isNotBlank() && password.isNotBlank()

    override fun toString(): String =
        "BootstrapSuperAdminProperties(username=***, password=***, fullName=***, specialization='$specialization', requirePasswordChange=$requirePasswordChange)"
}
