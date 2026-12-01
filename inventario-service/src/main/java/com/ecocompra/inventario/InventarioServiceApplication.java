package com.ecocompra.inventario;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.web.WebApplicationInitializer;

/**
 * Servicio independiente de consultas de inventario.
 * Se ejecuta solo (puerto 8081) o como WAR dentro de Tomcat 11.
 * Implementa WebApplicationInitializer de forma directa, como pide Spring Boot para servidores como WebLogic.
 */
@SpringBootApplication
public class InventarioServiceApplication extends SpringBootServletInitializer implements WebApplicationInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(InventarioServiceApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(InventarioServiceApplication.class, args);
    }
}
