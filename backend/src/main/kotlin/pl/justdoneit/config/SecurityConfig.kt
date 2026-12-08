package pl.justdoneit.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.RequestMatcher
import pl.justdoneit.auth.AuthErrorCodes
import pl.justdoneit.auth.JwtAuthenticationFilter
import pl.justdoneit.auth.JwtService
import pl.justdoneit.auth.MustChangePasswordFilter
import pl.justdoneit.shared.ProblemDetailResponseWriter
import pl.justdoneit.user.UserRepository

@Configuration
@EnableMethodSecurity
class SecurityConfig(
    private val jwtService: JwtService,
    private val userRepository: UserRepository,
    private val problemDetailResponseWriter: ProblemDetailResponseWriter,
    @Value("\${app.openapi.enabled:true}")
    private val openApiEnabled: Boolean
) {
    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val publicMatchers = buildPublicMatchers()
        val passwordChangeAllowedMatchers = publicMatchers + listOf(
            matcher(HttpMethod.POST, "/api/v1/auth/change-password"),
            matcher(HttpMethod.GET, "/api/v1/me")
        )

        val jwtAuthenticationFilter = JwtAuthenticationFilter(jwtService, userRepository)
        val mustChangePasswordFilter = MustChangePasswordFilter(
            allowedMatchers = passwordChangeAllowedMatchers,
            problemDetailResponseWriter = problemDetailResponseWriter
        )

        return http
            .csrf { it.disable() }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint(unauthorizedEntryPoint())
            }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(*publicMatchers.toTypedArray()).permitAll()
                auth.anyRequest().authenticated()
            }
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterAfter(mustChangePasswordFilter, JwtAuthenticationFilter::class.java)
            .build()
    }

    private fun buildPublicMatchers(): List<RequestMatcher> = buildList {
        add(matcher(HttpMethod.POST, "/api/v1/auth/login"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/refresh"))
        add(matcher(HttpMethod.POST, "/api/v1/auth/logout"))
        add(matcher(HttpMethod.GET, "/actuator/health"))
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
                code = AuthErrorCodes.UNAUTHORIZED,
                detail = "Authentication required"
            )
        }
}
