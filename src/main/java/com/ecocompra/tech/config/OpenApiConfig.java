package com.ecocompra.tech.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {
    @Bean OpenAPI ecoCompraApi() {
        return new OpenAPI().info(new Info().title("EcoCompra Tech API").version("Actividad 07")
            .description("Productos paginados, clientes, ventas transaccionales, usuarios y consultas al servicio independiente de inventario. Inicie sesion en /api/auth/login y use Authorize con el JWT. Los roles se verifican en Spring Security."))
            .components(new Components().addSecuritySchemes("bearerAuth",new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
            .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
