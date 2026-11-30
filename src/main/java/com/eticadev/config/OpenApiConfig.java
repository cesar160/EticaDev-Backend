package com.eticadev.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documentacion Swagger UI derivada del contrato publico v1.0. */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI eticaDevOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("EticaDev API")
                        .version("1.0")
                        .description("API unica para Android y Web. Prefijo /api/v1. Fuente: contratos/openapi.yaml"))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access JWT de corta vida; en Web se usa mediante el BFF de Next.js.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
