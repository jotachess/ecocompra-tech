package com.ecocompra.inventario;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class InventarioApiTest {

    private static final String SECRETO = "solo-pruebas-automatizadas-32-bytes-ecocompra";

    @Autowired MockMvc mvc;

    private static String token(String secreto, String emisor, String audiencia, List<String> roles, long segundos) {
        var clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        Instant ahora = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(emisor).subject("prueba").audience(List.of(audiencia))
                .issuedAt(ahora.minusSeconds(900)).expiresAt(ahora.plusSeconds(segundos)).claim("roles", roles).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static String valido(String rol) {
        return token(SECRETO, "ecocompra-tech", "ecocompra-api", List.of(rol), 600);
    }

    private ResultActions consultar(String ruta, String jwt) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(java.net.URI.create(ruta));
        if (jwt != null) req.header("Authorization", "Bearer " + jwt);
        return mvc.perform(req);
    }

    @Test void estadoEsPublico() throws Exception {
        consultar("/api/inventario/estado", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.servicio").value("inventario-service")).andExpect(jsonPath("$.estado").value("UP"));
    }

    @Test void sinTokenResponde401() throws Exception {
        consultar("/api/inventario/resumen", null).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));
    }

    @Test void firmaEmisorAudienciaOVencimientoIncorrectosResponden401() throws Exception {
        consultar("/api/inventario/resumen", token("otro-secreto-de-al-menos-32-bytes-xxxxx", "ecocompra-tech", "ecocompra-api", List.of("ADMIN"), 600))
            .andExpect(status().isUnauthorized());
        consultar("/api/inventario/resumen", token(SECRETO, "otro-emisor", "ecocompra-api", List.of("ADMIN"), 600))
            .andExpect(status().isUnauthorized());
        consultar("/api/inventario/resumen", token(SECRETO, "ecocompra-tech", "otra-api", List.of("ADMIN"), 600))
            .andExpect(status().isUnauthorized());
        consultar("/api/inventario/resumen", token(SECRETO, "ecocompra-tech", "ecocompra-api", List.of("ADMIN"), -120))
            .andExpect(status().isUnauthorized());
    }

    @Test void rolDesconocidoResponde403() throws Exception {
        consultar("/api/inventario/resumen", valido("INVITADO")).andExpect(status().isForbidden());
    }

    @Test void resumenCalculaTotales() throws Exception {
        consultar("/api/inventario/resumen", valido("VENDEDOR")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalProductos").value(4))
            .andExpect(jsonPath("$.unidadesTotales").value(28))
            .andExpect(jsonPath("$.sinStock").value(1))
            .andExpect(jsonPath("$.bajoStock").value(2))
            .andExpect(jsonPath("$.umbral").value(5))
            .andExpect(jsonPath("$.valorInventario").value(hasToString(startsWith("20550"))));
    }

    @Test void umbralCambiaLaClasificacion() throws Exception {
        consultar("/api/inventario/resumen?umbral=3", valido("ADMIN")).andExpect(status().isOk())
            .andExpect(jsonPath("$.bajoStock").value(1)).andExpect(jsonPath("$.umbral").value(3));
    }

    @Test void productosOrdenadosPorStockConEstado() throws Exception {
        consultar("/api/inventario/productos", valido("ADMIN")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(4))
            .andExpect(jsonPath("$[0].nombre").value("Monitor prueba"))
            .andExpect(jsonPath("$[0].estado").value("SIN_STOCK"))
            .andExpect(jsonPath("$[1].estado").value("BAJO_STOCK"))
            .andExpect(jsonPath("$[2].estado").value("BAJO_STOCK"))
            .andExpect(jsonPath("$[3].estado").value("DISPONIBLE"))
            .andExpect(jsonPath("$[3].categoria").value("Equipos de prueba"));
    }

    @Test void productoPorIdY404() throws Exception {
        consultar("/api/inventario/productos/3", valido("ADMIN")).andExpect(status().isOk())
            .andExpect(jsonPath("$.stock").value(3)).andExpect(jsonPath("$.estado").value("BAJO_STOCK"));
        consultar("/api/inventario/productos/999", valido("ADMIN")).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value(containsString("999")));
    }

    @Test void alertasExcluyenDisponibles() throws Exception {
        consultar("/api/inventario/alertas", valido("VENDEDOR")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[*].estado", not(hasItem("DISPONIBLE"))));
    }

    @Test void parametrosInvalidosResponden400() throws Exception {
        consultar("/api/inventario/resumen?umbral=-1", valido("ADMIN")).andExpect(status().isBadRequest());
        consultar("/api/inventario/resumen?umbral=1001", valido("ADMIN")).andExpect(status().isBadRequest());
        consultar("/api/inventario/resumen?umbral=abc", valido("ADMIN")).andExpect(status().isBadRequest());
        consultar("/api/inventario/productos/0", valido("ADMIN")).andExpect(status().isBadRequest());
    }

    @Test void servicioEsDeSoloLectura() throws Exception {
        mvc.perform(post("/api/inventario/productos").header("Authorization", "Bearer " + valido("ADMIN"))
                .contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        mvc.perform(delete("/api/inventario/productos/1").header("Authorization", "Bearer " + valido("ADMIN")))
            .andExpect(status().isForbidden());
    }

    @Test void contratoOpenApiPublicado() throws Exception {
        consultar("/v3/api-docs", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/inventario/resumen']").exists());
    }
}
