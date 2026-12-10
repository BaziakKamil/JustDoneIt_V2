package pl.justdoneit.user

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.bootstrap-admin")
data class BootstrapAdminProperties(
    val phone: String = "",
    val password: String = "",
    val fullName: String = "Administrator",
    val specialization: String = "admin"
) {
    init {
        require(phone.isBlank() == password.isBlank()) {
            "Both app.bootstrap-admin.phone and app.bootstrap-admin.password must be set together"
        }
    }

    val isConfigured: Boolean
        get() = phone.isNotBlank() && password.isNotBlank()

    override fun toString(): String =
        "BootstrapAdminProperties(phone=***, password=***, fullName='$fullName', specialization='$specialization')"
}
