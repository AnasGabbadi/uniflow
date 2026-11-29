package com.isga.uniflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Description générale de l'API affichée dans Swagger UI et dans /v3/api-docs (IP-42).
 * Le détail de chaque route est porté par les annotations des contrôleurs.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI uniflowOpenApi() {
        return new OpenAPI().info(new Info()
                .title("UniFlow API")
                .version("1.0.0")
                .description("API REST de gestion des étudiants, des formations et des inscriptions. "
                        + "Les erreurs suivent le format décrit dans docs/api-contract.md."));
    }
}
