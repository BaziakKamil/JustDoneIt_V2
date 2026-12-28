package pl.justdoneit.config

import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.filter.OncePerRequestFilter
import pl.justdoneit.shared.ErrorCodes
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.ProblemDetailResponseWriter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Enforces a strict byte cap on non-multipart request bodies (e.g. JSON on permitAll() auth endpoints)
 * before Spring MVC deserialization, preventing unauthenticated memory-exhaustion DoS.
 */
class JsonBodySizeLimitFilter(
    private val problemDetailResponseWriter: ProblemDetailResponseWriter,
    private val maxBodyBytes: Long = DEFAULT_MAX_BODY_BYTES
) : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val contentType = request.contentType
        if (contentType != null && contentType.lowercase(Locale.ROOT).startsWith(MediaType.MULTIPART_FORM_DATA_VALUE)) {
            filterChain.doFilter(request, response)
            return
        }

        if (request.contentLengthLong > maxBodyBytes) {
            writePayloadTooLarge(request, response)
            return
        }

        val wrappedRequest = BoundedBodyHttpServletRequest(request, maxBodyBytes)
        try {
            filterChain.doFilter(wrappedRequest, response)
        } catch (ex: Exception) {
            if (isPayloadTooLarge(ex) && !response.isCommitted) {
                writePayloadTooLarge(request, response)
                return
            }
            throw ex
        }
    }

    private fun isPayloadTooLarge(ex: Throwable?): Boolean {
        var current = ex
        while (current != null) {
            if (current is PayloadTooLargeException) return true
            current = current.cause
        }
        return false
    }

    private fun writePayloadTooLarge(request: HttpServletRequest, response: HttpServletResponse) {
        problemDetailResponseWriter.write(
            request = request,
            response = response,
            status = HttpStatus.CONTENT_TOO_LARGE,
            code = ErrorCodes.FILE_TOO_LARGE,
            detail = "Request body exceeds maximum allowed size"
        )
    }

    private class BoundedBodyHttpServletRequest(
        request: HttpServletRequest,
        private val maxBytes: Long
    ) : HttpServletRequestWrapper(request) {

        private var boundedStream: ServletInputStream? = null
        private var cachedReader: BufferedReader? = null

        override fun getInputStream(): ServletInputStream {
            val existing = boundedStream
            if (existing != null) return existing
            val created = BoundedServletInputStream(super.getInputStream(), maxBytes)
            boundedStream = created
            return created
        }

        override fun getReader(): BufferedReader {
            val existing = cachedReader
            if (existing != null) return existing
            val charset = characterEncoding?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() }
                ?: StandardCharsets.UTF_8
            val created = BufferedReader(InputStreamReader(getInputStream(), charset))
            cachedReader = created
            return created
        }
    }

    private class BoundedServletInputStream(
        private val delegate: ServletInputStream,
        private val maxBytes: Long
    ) : ServletInputStream() {

        private var totalRead = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) {
                totalRead += 1
                checkLimit()
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) {
                totalRead += n
                checkLimit()
            }
            return n
        }

        override fun isFinished(): Boolean = delegate.isFinished
        override fun isReady(): Boolean = delegate.isReady
        override fun setReadListener(readListener: ReadListener) = delegate.setReadListener(readListener)
        override fun close() = delegate.close()

        private fun checkLimit() {
            if (totalRead > maxBytes) {
                throw PayloadTooLargeException(message = "Request body exceeds maximum allowed size")
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_BODY_BYTES = 256L * 1024L // 256 KB
    }
}
