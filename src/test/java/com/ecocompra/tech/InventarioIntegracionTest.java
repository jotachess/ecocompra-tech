package com.ecocompra.tech;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.ecocompra.tech.security.*;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Actividad 07: comunicación entre el sistema principal y el servicio de inventario.
 * Un servidor HTTP simulado reemplaza a inventario-service para comprobar el contrato,
 * el reenvío del JWT y la traducción de errores remotos.
 */
@SpringBootTest @AutoConfigureMockMvc
class InventarioIntegracionTest {

    static HttpServer simulado;
    static final AtomicReference<String> ultimaAutorizacion = new AtomicReference<>();
    static final AtomicReference<String> ultimaConsulta = new AtomicReference<>();

    @Autowired MockMvc mvc; @Autowired ObjectMapper mapper;
    @Autowired UsuarioRepository usuarios; @Autowired PasswordEncoder encoder;

    @BeforeAll static void iniciarSimulado() throws IOException {
        simulado = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        simulado.createContext("/api/inventario/", InventarioIntegracionTest::responder);
        simulado.start();
    }

    @AfterAll static void detenerSimulado() { simulado.stop(0); }

    @DynamicPropertySource static void url(DynamicPropertyRegistry r) {
        r.add("inventario.url", () -> "http://127.0.0.1:" + simulado.getAddress().getPort());
    }

    static void responder(HttpExchange ex) throws IOException {
        ultimaAutorizacion.set(ex.getRequestHeaders().getFirst("Authorization"));
        String ruta = ex.getRequestURI().getPath();
        String query = ex.getRequestURI().getRawQuery();
        ultimaConsulta.set(query);
        int codigo = 200; String cuerpo;
        if (query != null && query.contains("umbral=-1")) {
            codigo = 400; cuerpo = "{\"status\":400,\"mensaje\":\"El umbral debe estar entre 0 y 1000.\"}";
        } else if (ruta.equals("/api/inventario/resumen")) {
            cuerpo = "{\"totalProductos\":4,\"unidadesTotales\":28,\"sinStock\":1,\"bajoStock\":2,\"umbral\":5,"
                   + "\"valorInventario\":20550.00,\"generadoEn\":\"2026-11-30 21:00:00\",\"campoNuevo\":true}";
        } else if (ruta.equals("/api/inventario/productos/7")) {
            cuerpo = "{\"idProducto\":7,\"nombre\":\"Monitor\",\"categoria\":\"Equipos\",\"stock\":0,\"precio\":500.00,\"estado\":\"SIN_STOCK\"}";
        } else if (ruta.equals("/api/inventario/productos/404")) {
            codigo = 404; cuerpo = "{\"status\":404,\"mensaje\":\"No existe un producto con id 404.\"}";
        } else if (ruta.equals("/api/inventario/productos/500")) {
            codigo = 500; cuerpo = "{\"status\":500,\"mensaje\":\"detalle interno que no debe mostrarse\"}";
        } else if (ruta.equals("/api/inventario/productos/401")) {
            codigo = 401; cuerpo = "{\"status\":401}";
        } else if (ruta.equals("/api/inventario/alertas")) {
            cuerpo = "[{\"idProducto\":7,\"nombre\":\"Monitor\",\"categoria\":\"Equipos\",\"stock\":0,\"precio\":500.00,\"estado\":\"SIN_STOCK\"}]";
        } else if (ruta.equals("/api/inventario/estado")) {
            cuerpo = "{\"servicio\":\"inventario-service\",\"estado\":\"UP\",\"version\":\"Actividad 07\"}";
        } else {
            codigo = 404; cuerpo = "{\"status\":404,\"mensaje\":\"Ruta no encontrada.\"}";
        }
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(codigo, bytes.length);
        try (var out = ex.getResponseBody()) { out.write(bytes); }
    }

    String token(String usuario, Rol rol) throws Exception {
        String clave = "ClaveInventarioA07!" + rol;
        Usuario u = usuarios.findByUsername(usuario).orElseGet(Usuario::new);
        u.setUsername(usuario); u.setRol(rol); u.setActivo(true); u.setPasswordHash(encoder.encode(clave));
        usuarios.saveAndFlush(u);
        String r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + usuario + "\",\"password\":\"" + clave + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(r).get("accessToken").asText();
    }

    ResultActions consultar(String ruta, String jwt) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(java.net.URI.create(ruta));
        if (jwt != null) req.header("Authorization", "Bearer " + jwt);
        return mvc.perform(req);
    }

    @BeforeEach void limpiar() { ultimaAutorizacion.set(null); ultimaConsulta.set(null); }

    @Test void resumenSeObtieneDelServicioYReenviaElJwt() throws Exception {
        String jwt = token("inv-admin", Rol.ADMIN);
        consultar("/api/inventario/resumen", jwt).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalProductos").value(4)).andExpect(jsonPath("$.sinStock").value(1))
            .andExpect(jsonPath("$.generadoEn").value("2026-11-30 21:00:00"))
            .andExpect(jsonPath("$.campoNuevo").doesNotExist());
        assertEquals("Bearer " + jwt, ultimaAutorizacion.get());
    }

    @Test void vendedorConsultaAlertasYSeReenviaElUmbral() throws Exception {
        consultar("/api/inventario/alertas?umbral=3", token("inv-vendedor", Rol.VENDEDOR)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].estado").value("SIN_STOCK"));
        assertEquals("umbral=3", ultimaConsulta.get());
    }

    @Test void productoPorIdY404Remoto() throws Exception {
        String jwt = token("inv-admin", Rol.ADMIN);
        consultar("/api/inventario/productos/7", jwt).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(0));
        consultar("/api/inventario/productos/404", jwt).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value("No existe un producto con id 404."));
    }

    @Test void validacionRemotaSeDevuelveComo400() throws Exception {
        consultar("/api/inventario/resumen?umbral=-1", token("inv-admin", Rol.ADMIN)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("El umbral debe estar entre 0 y 1000."));
    }

    @Test void errorInternoRemotoNoSeExpone() throws Exception {
        consultar("/api/inventario/productos/500", token("inv-admin", Rol.ADMIN)).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("interno"))));
    }

    @Test void credencialRechazadaPorElServicioEs502() throws Exception {
        consultar("/api/inventario/productos/401", token("inv-admin", Rol.ADMIN)).andExpect(status().isBadGateway());
    }

    @Test void estadoDeLaComunicacion() throws Exception {
        consultar("/api/inventario/estado", token("inv-admin", Rol.ADMIN)).andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("UP"));
    }

    @Test void sinTokenNoSeConsultaElServicio() throws Exception {
        consultar("/api/inventario/resumen", null).andExpect(status().isUnauthorized());
        assertNull(ultimaAutorizacion.get());
    }
}
