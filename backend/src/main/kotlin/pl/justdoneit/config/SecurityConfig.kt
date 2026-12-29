package pl.justdoneit.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.firewall.RequestRejectedHandler
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
import org.springframework.security.web.header.writers.StaticHeadersWriter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.RequestMatcher
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import pl.justdoneit.auth.JwtAuthenticationFilter
import pl.justdoneit.auth.JwtService
import pl.justdoneit.auth.MustChangePasswordFilter
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.shared.ErrorCodes
import pl.justdoneit.shared.HttpPreconditions
import pl.justdoneit.shared.ProblemDetailResponseWriter

@Configuration
@EnableMethodSecurity
class SecurityConfig(
    private val jwtService: JwtService,
    private val userAuthStateCache: UserAuthStateCache,
    private val problemDetailResponseWriter: ProblemDetailResponseWriter,
    private val corsProperties: CorsProperties,
    @Value("\${app.openapi.enabled:false}")
    private val openApiEnabled: Boolean
) {
    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun requestRejectedHandler(): RequestRejectedHandler =
        RequestRejectedHandler { request, response, _ ->
            problemDetailResponseWriter.write(
                request = request,
                response = response,
                status = HttpStatus.BAD_REQUEST,
                code = ErrorCodes.MALFORMED_REQUEST,
                detail = "Request contains rejected characters or headers"
            )
        }

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val publicMatchers = buildPublicMatchers()
        val passwordChangeAllowedMatchers = publicMatchers + listOf(
            matcher(HttpMethod.POST, "/api/v1/auth/change-password"),
            matcher(HttpMethod.GET, "/api/v1/me")
        )

        val jsonBodySizeLimitFilter = JsonBodySizeLimitFilter(problemDetailResponseWriter)
        val jwtAuthenticationFilter = JwtAuthenticationFilter(jwtService, userAuthStateCache)
        val mustChangePasswordFilter = MustChangePasswordFilter(
            allowedMatchers = passwordChangeAllowedMatchers,
            problemDetailResponseWriter = problemDetailResponseWriter
        )
        val apiCspWriter = DelegatingRequestMatcherHeaderWriter(
            PathPatternRequestMatcher.withDefaults().matcher("/api/**"),
            StaticHeadersWriter("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
        )

        return http
            .cors { it.configurationSource(corsConfigurationSource()) }
            .csrf { it.disable() }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .headers { headers ->
                headers.contentTypeOptions {}
                headers.frameOptions { it.deny() }
                headers.referrerPolicy { it.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER) }
                headers.permissionsPolicyHeader { it.policy("camera=(), microphone=(), geolocation=()") }
                headers.httpStrictTransportSecurity { hsts ->
                    hsts.includeSubDomains(true)
                    hsts.maxAgeInSeconds(HSTS_MAX_AGE_SECONDS)
                }
                headers.addHeaderWriter(apiCspWriter)
            }
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint(unauthorizedEntryPoint())
                exceptions.accessDeniedHandler(accessDeniedHandler())
            }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(*publicMatchers.toTypedArray()).permitAll()
                auth.requestMatchers(matcher(HttpMethod.GET, "/actuator/info")).hasAnyRole("SUPER_ADMIN", "ADMIN")
                auth.requestMatchers(PathPatternRequestMatcher.withDefaults().matcher("/api/v1/platform/**"))
                    .hasRole("SUPER_ADMIN")
                auth.requestMatchers(PathPatternRequestMatcher.withDefaults().matcher("/api/v1/projects/**"))
                    .hasAnyRole("ADMIN", "SUPERVISOR", "WORKER")
                auth.requestMatchers(PathPatternRequestMatcher.withDefaults().matcher("/api/v1/users/**"))
                    .hasAnyRole("ADMIN", "SUPERVISOR")
                auth.requestMatchers(PathPatternRequestMatcher.withDefaults().matcher("/api/v1/notifications/**"))
                    .hasAnyRole("ADMIN", "SUPERVISOR", "WORKER")
                auth.anyRequest().authenticated()
            }
            .addFilterBefore(jsonBodySizeLimitFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterAfter(mustChangePasswordFilter, JwtAuthenticationFilter::class.java)
            .build()
    }

    private fun corsConfigurationSource(): CorsConfigurationSource {
        val source = UrlBasedCorsConfigurationSource()
        if (corsProperties.sanitizedOrigins.isEmpty()) {
            return source
        }
        val config = CorsConfiguration().apply {
            allowedOrigins = corsProperties.sanitizedOrigins
            allowedMethods = ALLOWED_CORS_METHODS
            allowedHeaders = ALLOWED_CORS_HEADERS
            exposedHeaders = EXPOSED_CORS_HEADERS
            allowCredentials = corsProperties.allowCredentials
            maxAge = CORS_MAX_AGE_SECONDS
        }
        source.registerCorsConfiguration("/api/**", config)
        return source
    }

    private fun buildPublicMatchers(): List<RequestMatcher> = buildList {
        add(matcher(HttpMethod.POST, "/api/v1/auth/login"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/refresh"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/logout"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/forgot-password"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/reset-password/confirm"))
        add(matcher(HttpMethod.GET, "/actuator/health"))
        add(matcher(HttpMethod.GET, "/actuator/health/liveness"))
        add(matcher(HttpMethod.GET, "/actuator/health/readiness"))
        if (openApiEnabled) {
            add(matcher(HttpMethod.GET, "/swagger-ui.html"))
            add(matcher(HttpMethod.GET, "/swagger-ui/**"))
            add(matcher(HttpMethod.GET, "/v3/api-docs"))
            add(matcher(HttpMethod.GET, "/v3/api-docs/**"))
        }
    }

    private fun matcher(method: HttpMethod, pattern: String): RequestMatcher =
        PathPatternRequestMatcher.withDefaults().matcher(method, pattern)

    private fun unauthorizedEntryPoint(): AuthenticationEntryPoint =
        AuthenticationEntryPoint { request, response, _ ->
            problemDetailResponseWriter.write(
                request = request,
                response = response,
                status = HttpStatus.UNAUTHORIZED,
                code = ErrorCodes.UNAUTHORIZED,
                detail = "Authentication required"
            )
        }

    private fun accessDeniedHandler(): AccessDeniedHandler =
        AccessDeniedHandler { request, response, _ ->
            problemDetailResponseWriter.write(
                request = request,
                response = response,
                status = HttpStatus.FORBIDDEN,
                code = ErrorCodes.FORBIDDEN,
                detail = "Access denied"
            )
        }

    companion object {
        private const val HSTS_MAX_AGE_SECONDS = 31_536_000L
        private const val CORS_MAX_AGE_SECONDS = 3_600L
        private val ALLOWED_CORS_METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        private val ALLOWED_CORS_HEADERS = listOf(
            HttpHeaders.AUTHORIZATION,
            HttpHeaders.CONTENT_TYPE,
            HttpHeaders.ACCEPT,
            HttpHeaders.IF_NONE_MATCH,
            HttpHeaders.IF_MATCH,
            "Idempotency-Key",
            "X-Requested-With",
            "X-Auth-Refresh-Transport"
        )
        private val EXPOSED_CORS_HEADERS = listOf(
            HttpHeaders.RETRY_AFTER,
            HttpHeaders.CONTENT_DISPOSITION,
            HttpHeaders.ETAG,
            HttpPreconditions.SERVER_TIME_HEADER
        )
    }
}
