package pl.justdoneit.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.UserRole

class JwtAuthenticationFilter(
    private val jwtService: JwtService,
    private val userAuthStateCache: UserAuthStateCache
) : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val bearerToken = extractBearerToken(request)
        if (bearerToken != null && SecurityContextHolder.getContext().authentication == null) {
            val parsed = jwtService.parseAccessToken(bearerToken)
            if (parsed != null) {
                val userState = userAuthStateCache.getOrLoad(parsed.userId)
                val tenantInvariantHolds = userState != null &&
                    ((userState.role == UserRole.SUPER_ADMIN) == (userState.companyId == null))
                if (userState != null &&
                    tenantInvariantHolds &&
                    userState.isActive &&
                    userState.companyActive &&
                    parsed.tokenVersion == userState.tokenVersion &&
                    parsed.companyId == userState.companyId &&
                    parsed.role == userState.role
                ) {
                    val principal = AuthenticatedUser(
                        userId = userState.userId,
                        role = userState.role,
                        mustChangePassword = userState.mustChangePassword,
                        companyId = userState.companyId
                    )
                    val authorities = listOf(SimpleGrantedAuthority("ROLE_${userState.role.name}"))
                    val authentication = UsernamePasswordAuthenticationToken(principal, null, authorities)
                    SecurityContextHolder.getContext().authentication = authentication
                }
            }
        }

        filterChain.doFilter(request, response)
    }

    private fun extractBearerToken(request: HttpServletRequest): String? {
        val header = request.getHeader(HttpHeaders.AUTHORIZATION) ?: return null
        if (!header.startsWith(BEARER_PREFIX, ignoreCase = true)) return null
        val token = header.substring(BEARER_PREFIX.length).trim()
        return token.ifEmpty { null }
    }

    companion object {
        private const val BEARER_PREFIX = "Bearer "
    }
}
