package pl.justdoneit.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.media.MapSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun openAPI(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("JustDoneIt API")
                .description("Backend REST API (/api/v1) for JustDoneIt v2")
                .version("v1")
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

    @Bean
    fun problemDetailSchemaCustomizer(): OpenApiCustomizer = OpenApiCustomizer { openApi ->
        val schemas = openApi.components?.schemas ?: return@OpenApiCustomizer
        val problemSchema = schemas["ProblemDetail"] ?: Schema<Any>().apply {
            type = "object"
            addProperty("type", StringSchema())
            addProperty("title", StringSchema())
            addProperty("status", Schema<Any>().apply { type = "integer"; format = "int32" })
            addProperty("detail", StringSchema())
            addProperty("instance", StringSchema())
            schemas["ProblemDetail"] = this
        }
        problemSchema.properties?.remove("properties")
        problemSchema.addProperty("code", StringSchema().description("Machine-readable error code"))
        problemSchema.addProperty(
            "fieldErrors",
            MapSchema().additionalProperties(StringSchema()).description("Field-level validation errors")
        )
        listOf("status", "detail", "code").forEach { field ->
            if (problemSchema.required?.contains(field) != true) {
                problemSchema.addRequiredItem(field)
            }
        }
    }

    companion object {
        private const val BEARER_SCHEME = "bearerAuth"
    }
}
