package pl.justdoneit.attachment

import org.springframework.core.io.FileSystemResource
import org.springframework.core.io.Resource
import org.springframework.stereotype.Service
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.ValidationException
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID

data class StoredFileResult(
    val bytesWritten: Long,
    val sha256Hex: String
)

interface FileStorageService {
    fun store(
        storageKey: String,
        inputStream: InputStream,
        maxBytes: Long = AttachmentFileValidator.MAX_FILE_SIZE_BYTES
    ): StoredFileResult

    fun loadAsResource(storageKey: String): Resource
    fun deleteIfExists(storageKey: String)
}

@Service
class LocalFileStorageService(
    storageProperties: StorageProperties
) : FileStorageService {

    private val rootDir: Path = Files.createDirectories(
        Path.of(storageProperties.rootPath).toAbsolutePath().normalize()
    ).toRealPath()

    override fun store(storageKey: String, inputStream: InputStream, maxBytes: Long): StoredFileResult {
        val target = resolveSafePath(storageKey)
        val parent = checkNotNull(target.parent) { "Storage target must have a parent directory" }
        Files.createDirectories(parent)
        val realParent = parent.toRealPath()
        require(realParent.startsWith(rootDir)) { "Storage directory escapes configured root" }

        val tempFile = Files.createTempFile(realParent, ".upload-", "-${UUID.randomUUID()}.tmp")
        try {
            val stored = copyBoundedAndHash(inputStream, tempFile, maxBytes)
            if (stored.bytesWritten == 0L) {
                throw ValidationException(mapOf("file" to "Uploaded file must not be empty"))
            }
            val safeTarget = realParent.resolve(target.fileName)
            moveReplacing(tempFile, safeTarget)
            return stored
        } catch (ex: Exception) {
            runCatching { Files.deleteIfExists(tempFile) }.onFailure { ex.addSuppressed(it) }
            throw ex
        }
    }

    override fun loadAsResource(storageKey: String): Resource {
        val target = resolveSafePath(storageKey)
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw ResourceNotFoundException("Attachment file not found", AttachmentErrorCodes.ATTACHMENT_NOT_FOUND)
        }
        val realTarget = target.toRealPath()
        require(realTarget.startsWith(rootDir) && realTarget != rootDir) {
            "Storage path escapes configured root directory"
        }
        return FileSystemResource(realTarget)
    }

    override fun deleteIfExists(storageKey: String) {
        val target = resolveSafePath(storageKey)
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return
        }
        require(!Files.isSymbolicLink(target)) { "Refusing to delete symbolic link" }
        val realParent = target.parent.toRealPath()
        require(realParent.startsWith(rootDir)) { "Storage path escapes configured root directory" }

        Files.deleteIfExists(realParent.resolve(target.fileName))
        cleanupEmptyParents(realParent)
    }

    private fun copyBoundedAndHash(inputStream: InputStream, destination: Path, maxBytes: Long): StoredFileResult {
        var total = 0L
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        val digest = MessageDigest.getInstance(SHA_256)
        Files.newOutputStream(destination).use { output ->
            while (true) {
                val read = inputStream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw PayloadTooLargeException(
                        message = "Uploaded file exceeds the maximum allowed size of 15 MB"
                    )
                }
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
            }
        }
        return StoredFileResult(
            bytesWritten = total,
            sha256Hex = HexFormat.of().formatHex(digest.digest())
        )
    }

    private fun moveReplacing(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: UnsupportedOperationException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun cleanupEmptyParents(startDir: Path) {
        var current: Path? = startDir
        while (current != null && current != rootDir && current.startsWith(rootDir)) {
            try {
                Files.delete(current)
                current = current.parent
            } catch (_: DirectoryNotEmptyException) {
                break
            } catch (_: IOException) {
                break
            }
        }
    }

    private fun resolveSafePath(storageKey: String): Path {
        require(storageKey.isNotBlank() && !storageKey.startsWith("/") && !storageKey.contains('\\') && !storageKey.contains("..")) {
            "Invalid storage key"
        }
        val resolved = rootDir.resolve(storageKey).normalize()
        require(resolved.startsWith(rootDir) && resolved != rootDir) {
            "Storage path escapes configured root directory"
        }
        return resolved
    }

    companion object {
        private const val COPY_BUFFER_SIZE = 8_192
        private const val SHA_256 = "SHA-256"
    }
}
