package pl.justdoneit.attachment

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.storage")
data class StorageProperties(
    val rootPath: String = "./storage",
    val maxAttachmentsPerProject: Int = 50,
    val maxProjectStorageBytes: Long = 200L * 1024L * 1024L
) {
    init {
        require(maxAttachmentsPerProject > 0) { "app.storage.max-attachments-per-project must be positive" }
        require(maxProjectStorageBytes > 0) { "app.storage.max-project-storage-bytes must be positive" }
    }
}
