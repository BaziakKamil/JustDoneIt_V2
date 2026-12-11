package pl.justdoneit.attachment

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.time.Clock
import java.time.Duration

@Component
class AttachmentTempCleanupJob(
    private val storageProperties: StorageProperties,
    private val clock: Clock
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "0 30 * * * *", zone = "UTC")
    fun purgeStaleTempFiles() {
        val rootDir = Path.of(storageProperties.rootPath).toAbsolutePath().normalize()
        if (!Files.isDirectory(rootDir)) return

        val cutoff = clock.instant().minus(STALE_TEMP_TTL)
        var deletedCount = 0

        Files.walkFileTree(
            rootDir,
            emptySet(),
            MAX_WALK_DEPTH,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    val name = file.fileName?.toString() ?: return FileVisitResult.CONTINUE
                    if (name.startsWith(TEMP_PREFIX) && name.endsWith(TEMP_SUFFIX) && attrs.isRegularFile) {
                        runCatching {
                            if (attrs.lastModifiedTime().toInstant().isBefore(cutoff) &&
                                !Files.isSymbolicLink(file) &&
                                Files.deleteIfExists(file)
                            ) {
                                deletedCount += 1
                            }
                        }.onFailure { ex ->
                            log.warn("Failed to purge stale temp attachment file: {}", name, ex)
                        }
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    log.debug("Skipping storage path during temp cleanup (may have been removed concurrently): {}", file.fileName)
                    return FileVisitResult.CONTINUE
                }
            }
        )

        if (deletedCount > 0) {
            log.info("Purged {} stale temporary attachment files older than {}", deletedCount, cutoff)
        }
    }

    companion object {
        private const val TEMP_PREFIX = ".upload-"
        private const val TEMP_SUFFIX = ".tmp"
        private const val MAX_WALK_DEPTH = 4
        private val STALE_TEMP_TTL: Duration = Duration.ofHours(1)
    }
}
