package com.ecocompra.tech;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.web.WebApplicationInitializer;

/**
 * Actividad 07: además de ejecutarse con su servidor embebido, la aplicación se despliega como WAR
 * en Apache Tomcat 11. Implementa WebApplicationInitializer de forma directa, como pide Spring Boot para WebLogic.
 */
@SpringBootApplication
public class EcocompraTechApplication extends SpringBootServletInitializer implements WebApplicationInitializer {

	@Override
	protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
		return builder.sources(EcocompraTechApplication.class);
	}

	public static void main(String[] args) {
		SpringApplication.run(EcocompraTechApplication.class, args);
	}

}
