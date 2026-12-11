package pl.justdoneit.attachment

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.storage")
data class StorageProperties(
    val rootPath: String = "./storage"
)
