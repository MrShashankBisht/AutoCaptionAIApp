package com.vakedit.server.security

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import java.net.URI

@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val jwtTokenProvider: JwtTokenProvider,
    private val objectMapper: ObjectMapper,
    @param:Value("\${vakedit.security.cors.allowed-origins:}")
    private val allowedOriginsRaw: String
) {

    @Bean
    fun jwtDecoder(): JwtDecoder = jwtTokenProvider.jwtDecoder

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val origins = allowedOriginsRaw
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val config = CorsConfiguration().apply {
            allowedOrigins = origins
            allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            allowedHeaders = listOf("Authorization", "Content-Type", "X-Requested-With")
            exposedHeaders = listOf("Location")
            allowCredentials = true
            maxAge = 3600L
        }
        return UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/**", config)
        }
    }

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val unauthorizedEntryPoint = AuthenticationEntryPoint { request, response, authException ->
            response.status = HttpStatus.UNAUTHORIZED.value()
            response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
            val problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED,
                authException?.message ?: "Authentication required"
            ).apply {
                title = "Unauthorized"
                instance = URI.create(request.requestURI)
            }
            objectMapper.writeValue(response.outputStream, problem)
        }

        http
            .cors { }
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .exceptionHandling { it.authenticationEntryPoint(unauthorizedEntryPoint) }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(
                    "/",
                    "/index.html",
                    "/privacy",
                    "/privacy/",
                    "/privacy-policy",
                    "/privacy-policy/",
                    "/privacy-policy.html",
                    "/delete-account",
                    "/delete-account/",
                    "/delete-account.html",
                    "/account-deletion",
                    "/account-deletion/",
                    "/account-deletion.html",
                    "/manifest.json",
                    "/sw.js",
                    "/*.js",
                    "/*.wasm",
                    "/*.map",
                    "/*.txt",
                    "/icons/**",
                    "/composeResources/**",
                    "/error",
                    "/api/v1/info",
                    "/api/v1/auth/**",
                    "/actuator/health",
                    "/actuator/health/**",
                    "/actuator/info",
                    "/swagger-ui.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**"
                ).permitAll()
                auth.anyRequest().authenticated()
            }
            .oauth2ResourceServer { oauth2 ->
                oauth2.authenticationEntryPoint(unauthorizedEntryPoint)
                oauth2.jwt { it.decoder(jwtTokenProvider.jwtDecoder) }
            }

        return http.build()
    }
}
