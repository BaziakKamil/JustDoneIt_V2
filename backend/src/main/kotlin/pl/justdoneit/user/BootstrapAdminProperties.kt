package pl.justdoneit.user

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.bootstrap-admin")
data class BootstrapAdminProperties(
    val companySlug: String = "justdoneit",
    val companyName: String = "JustDoneIt",
    val username: String = "",
    val password: String = "",
    val fullName: String = "Administrator",
    val email: String = "",
    val phone: String = "",
    val specialization: String = "admin",
    val requirePasswordChange: Boolean = true
) {
    init {
        require(username.isBlank() == password.isBlank()) {
            "Both app.bootstrap-admin.username and app.bootstrap-admin.password must be set together"
        }
    }

    val isConfigured: Boolean
        get() = username.isNotBlank() && password.isNotBlank()

    override fun toString(): String =
        "BootstrapAdminProperties(username=***, password=***, fullName=***, specialization='$specialization', requirePasswordChange=$requirePasswordChange)"
}
