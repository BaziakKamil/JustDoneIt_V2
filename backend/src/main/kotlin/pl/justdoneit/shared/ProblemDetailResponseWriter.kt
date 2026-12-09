package pl.justdoneit.shared

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.net.URI

object ProblemDetails {
    fun create(
        status: HttpStatus,
        code: String,
        detail: String,
        request: HttpServletRequest,
        fieldErrors: Map<String, String>? = null
    ): ProblemDetail = ProblemDetail.forStatusAndDetail(status, detail).apply {
        instance = runCatching { URI.create(request.requestURI) }.getOrNull()
        setProperty("code", code)
        if (!fieldErrors.isNullOrEmpty()) {
            setProperty("fieldErrors", fieldErrors)
        }
    }
}

@Component
class ProblemDetailResponseWriter(
    private val objectMapper: ObjectMapper
) {
    fun write(
        request: HttpServletRequest,
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
        detail: String
    ) {
        val problem = ProblemDetails.create(status, code, detail, request)
        response.status = status.value()
        response.characterEncoding = Charsets.UTF_8.name()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        objectMapper.writeValue(response.outputStream, problem)
    }
}
