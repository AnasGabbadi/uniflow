package com.isga.uniflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Teste la description générale de l'API, sans démarrer Spring. */
class OpenApiConfigTest {

    @Test
    void laDescriptionDeLApiContientLeTitreLaVersionEtLaDescription() {
        OpenAPI openApi = new OpenApiConfig().uniflowOpenApi();

        assertEquals("UniFlow API", openApi.getInfo().getTitle());
        assertEquals("1.0.0", openApi.getInfo().getVersion());
        assertNotNull(openApi.getInfo().getDescription());
    }
}
