package com.ecocompra.tech;

import java.net.ServerSocket;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import com.ecocompra.tech.security.*;
import tools.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Actividad 07: si inventario-service está apagado, el sistema principal responde 503 y sigue funcionando. */
@SpringBootTest @AutoConfigureMockMvc
class InventarioNoDisponibleTest {

    @Autowired MockMvc mvc; @Autowired ObjectMapper mapper;
    @Autowired UsuarioRepository usuarios; @Autowired PasswordEncoder encoder;

    static final int PUERTO_SIN_SERVICIO = puertoLibre();

    static int puertoLibre() {
        try (var socket = new ServerSocket(0)) { return socket.getLocalPort(); }
        catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }

    @DynamicPropertySource static void urlSinServicio(DynamicPropertyRegistry r) {
        r.add("inventario.url", () -> "http://127.0.0.1:" + PUERTO_SIN_SERVICIO);
        r.add("inventario.timeout-conexion-ms", () -> "1000");
    }

    @Test void servicioApagadoResponde503ElRestoSigueDisponible() throws Exception {
        Usuario u = usuarios.findByUsername("inv-caido").orElseGet(Usuario::new);
        u.setUsername("inv-caido"); u.setRol(Rol.ADMIN); u.setActivo(true);
        u.setPasswordHash(encoder.encode("ClaveInventarioCaidoA07!"));
        usuarios.saveAndFlush(u);
        String r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"inv-caido\",\"password\":\"ClaveInventarioCaidoA07!\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String jwt = mapper.readTree(r).get("accessToken").asText();

        mvc.perform(get("/api/inventario/resumen").header("Authorization", "Bearer " + jwt))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.mensaje").value("El servicio de inventario no está disponible en este momento. Intente nuevamente."));
        mvc.perform(get("/api/productos").header("Authorization", "Bearer " + jwt)).andExpect(status().isOk());
    }
}
