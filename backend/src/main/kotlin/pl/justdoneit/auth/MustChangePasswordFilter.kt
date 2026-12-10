package pl.justdoneit.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.util.matcher.RequestMatcher
import org.springframework.web.filter.OncePerRequestFilter
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ProblemDetailResponseWriter

class MustChangePasswordFilter(
    private val allowedMatchers: List<RequestMatcher>,
    private val problemDetailResponseWriter: ProblemDetailResponseWriter
) : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val principal = SecurityContextHolder.getContext().authentication?.principal as? AuthenticatedUser
        if (principal != null && principal.mustChangePassword && allowedMatchers.none { it.matches(request) }) {
            problemDetailResponseWriter.write(
                request = request,
                response = response,
                status = HttpStatus.FORBIDDEN,
                code = AuthErrorCodes.PASSWORD_CHANGE_REQUIRED,
                detail = "Password change is required before accessing this resource"
            )
            return
        }

        filterChain.doFilter(request, response)
    }
}
