package pl.justdoneit.attachment

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import pl.justdoneit.shared.CryptoHashing
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.ValidationException
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat

class LocalFileStorageServiceTest {

    @Test
    fun `stores, loads, deletes files and cleans up empty parent directories`(@TempDir tempDir: Path) {
        val service = LocalFileStorageService(StorageProperties(tempDir.toString()))
        val payload = "hello-attachment".toByteArray()
        val key = "attachments/proj-1/att-1"

        val stored = service.store(key, ByteArrayInputStream(payload))
        assertEquals(payload.size.toLong(), stored.bytesWritten)
        val expectedSha256 = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(payload)
        )
        assertEquals(expectedSha256, stored.sha256Hex)
        assertEquals(CryptoHashing.sha256Hex("hello-attachment"), stored.sha256Hex)

        val resource = service.loadAsResource(key)
        assertArrayEquals(payload, resource.inputStream.use { it.readAllBytes() })

        service.deleteIfExists(key)
        assertFalse(Files.exists(tempDir.resolve(key)))
        assertFalse(Files.exists(tempDir.resolve("attachments/proj-1")))
        assertFalse(Files.exists(tempDir.resolve("attachments")))
        // Root directory itself is preserved
        assertTrue(Files.isDirectory(tempDir))

        // Deleting non-existent key is idempotent
        service.deleteIfExists(key)
        assertThrows(ResourceNotFoundException::class.java) {
            service.loadAsResource(key)
        }
    }

    @Test
    fun `enforces streaming maxBytes cap, rejects empty streams, and leaves no temp files`(@TempDir tempDir: Path) {
        val service = LocalFileStorageService(StorageProperties(tempDir.toString()))
        val key = "attachments/proj-2/att-oversized"

        assertThrows(PayloadTooLargeException::class.java) {
            service.store(key, ByteArrayInputStream(ByteArray(100)), maxBytes = 64)
        }
        assertFalse(Files.exists(tempDir.resolve(key)))
        val remainingFiles = Files.walk(tempDir).use { stream ->
            stream.filter { Files.isRegularFile(it) }.toList()
        }
        assertTrue(remainingFiles.isEmpty(), "Expected no leftover temp files, found: $remainingFiles")

        assertThrows(ValidationException::class.java) {
            service.store("attachments/proj-2/att-empty", ByteArrayInputStream(ByteArray(0)), maxBytes = 64)
        }
    }

    @Test
    fun `rejects path traversal keys and symlink escapes`(@TempDir tempDir: Path) {
        val storageRoot = Files.createDirectories(tempDir.resolve("storage"))
        val outsideFile = Files.writeString(tempDir.resolve("secret.txt"), "top-secret")
        val service = LocalFileStorageService(StorageProperties(storageRoot.toString()))

        for (badKey in listOf("", "   ", "/etc/passwd", "../secret.txt", "attachments/../../secret.txt", "a\\b")) {
            assertThrows(IllegalArgumentException::class.java) {
                service.store(badKey, ByteArrayInputStream("x".toByteArray()))
            }
            assertThrows(IllegalArgumentException::class.java) {
                service.loadAsResource(badKey)
            }
            assertThrows(IllegalArgumentException::class.java) {
                service.deleteIfExists(badKey)
            }
        }

        // Symlinked target file pointing outside root must be rejected on load and delete
        val projectDir = Files.createDirectories(storageRoot.resolve("attachments/proj-sym"))
        Files.createSymbolicLink(projectDir.resolve("evil"), outsideFile)

        assertThrows(ResourceNotFoundException::class.java) {
            service.loadAsResource("attachments/proj-sym/evil")
        }
        assertThrows(IllegalArgumentException::class.java) {
            service.deleteIfExists("attachments/proj-sym/evil")
        }
        assertTrue(Files.exists(outsideFile))

        // Symlinked directory pointing outside root must be rejected on store
        val outsideDir = Files.createDirectories(tempDir.resolve("outside-dir"))
        Files.createSymbolicLink(storageRoot.resolve("attachments/proj-escape"), outsideDir)
        assertThrows(IllegalArgumentException::class.java) {
            service.store("attachments/proj-escape/att-1", ByteArrayInputStream("data".toByteArray()))
        }
    }
}
