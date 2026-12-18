package com.vakedit.server.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun vakeditOpenApi(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("VakEdit Cloud Sync API")
                .version("v1")
                .description(
                    "Optional offline-first backup and multi-device sync backend for VakEdit " +
                        "(Google/LinkedIn OAuth2, User Profile, and JSON Project CRUD)."
                )
        )
        .addSecurityItem(SecurityRequirement().addList(BEARER_SCHEME))
        .components(
            Components().addSecuritySchemes(
                BEARER_SCHEME,
                SecurityScheme()
                    .name(BEARER_SCHEME)
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
            )
        )

    companion object {
        const val BEARER_SCHEME = "bearerAuth"
    }
}
