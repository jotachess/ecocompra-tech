package com.ecocompra.tech.integracion;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;
import com.ecocompra.tech.dto.InventarioDtos.*;
import com.ecocompra.tech.exception.ServicioRemotoException;

/**
 * Cliente HTTP del servicio independiente de inventario (Actividad 07).
 * Reenvía el JWT del usuario autenticado y traduce las fallas remotas a errores HTTP comprensibles.
 */
@Component
public class InventarioClient {

    private static final Logger log = LoggerFactory.getLogger(InventarioClient.class);
    private static final String NO_DISPONIBLE = "El servicio de inventario no está disponible en este momento. Intente nuevamente.";

    private final RestClient http;

    public InventarioClient(@Value("${inventario.url:http://localhost:8081}") String baseUrl,
                            @Value("${inventario.timeout-conexion-ms:2000}") long conexionMs,
                            @Value("${inventario.timeout-lectura-ms:5000}") long lecturaMs) {
        var jdk = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(conexionMs)).build();
        var fabrica = new JdkClientHttpRequestFactory(jdk);
        fabrica.setReadTimeout(Duration.ofMillis(lecturaMs));
        this.http = RestClient.builder()
                .baseUrl(baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl)
                .requestFactory(fabrica)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public EstadoServicio estado() {
        return llamar(u -> u.path("/api/inventario/estado").build(), new ParameterizedTypeReference<EstadoServicio>() {});
    }

    public ResumenInventario resumen(Integer umbral) {
        return llamar(u -> conUmbral(u.path("/api/inventario/resumen"), umbral),
                new ParameterizedTypeReference<ResumenInventario>() {});
    }

    public List<ProductoInventario> productos(Integer umbral) {
        return llamar(u -> conUmbral(u.path("/api/inventario/productos"), umbral),
                new ParameterizedTypeReference<List<ProductoInventario>>() {});
    }

    public ProductoInventario producto(long idProducto, Integer umbral) {
        return llamar(u -> conUmbral(u.path("/api/inventario/productos/{id}"), umbral, idProducto),
                new ParameterizedTypeReference<ProductoInventario>() {});
    }

    public List<ProductoInventario> alertas(Integer umbral) {
        return llamar(u -> conUmbral(u.path("/api/inventario/alertas"), umbral),
                new ParameterizedTypeReference<List<ProductoInventario>>() {});
    }

    private static URI conUmbral(UriBuilder builder, Integer umbral, Object... variables) {
        if (umbral != null) builder.queryParam("umbral", umbral);
        return builder.build(variables);
    }

    private <T> T llamar(Function<UriBuilder, URI> uri, ParameterizedTypeReference<T> tipo) {
        try {
            String token = tokenActual();
            T cuerpo = http.get().uri(uri)
                    .headers(h -> { if (token != null) h.setBearerAuth(token); })
                    .retrieve().body(tipo);
            if (cuerpo == null) throw new ServicioRemotoException(HttpStatus.BAD_GATEWAY,
                    "El servicio de inventario devolvió una respuesta vacía.");
            return cuerpo;
        } catch (RestClientResponseException ex) {
            throw traducir(ex);
        } catch (ResourceAccessException ex) {
            log.warn("Servicio de inventario inaccesible: {}", ex.getMessage());
            throw new ServicioRemotoException(HttpStatus.SERVICE_UNAVAILABLE, NO_DISPONIBLE);
        } catch (RestClientException ex) {
            log.warn("Respuesta no interpretable del servicio de inventario", ex);
            throw new ServicioRemotoException(HttpStatus.BAD_GATEWAY,
                    "El servicio de inventario devolvió una respuesta no válida.");
        }
    }

    private static ServicioRemotoException traducir(RestClientResponseException ex) {
        int codigo = ex.getStatusCode().value();
        String mensajeRemoto = mensaje(ex);
        if (codigo == 400 || codigo == 404) {
            return new ServicioRemotoException(HttpStatus.valueOf(codigo),
                    mensajeRemoto != null ? mensajeRemoto : "Consulta de inventario rechazada.");
        }
        if (codigo == 401 || codigo == 403) {
            // El usuario ya fue validado por el backend principal: un rechazo aquí indica configuración distinta.
            log.error("El servicio de inventario rechazó la credencial reenviada (HTTP {}). Revise JWT_SECRET.", codigo);
            return new ServicioRemotoException(HttpStatus.BAD_GATEWAY,
                    "El servicio de inventario rechazó la credencial. Revise la configuración compartida.");
        }
        log.warn("El servicio de inventario respondió HTTP {}", codigo);
        return new ServicioRemotoException(HttpStatus.SERVICE_UNAVAILABLE, NO_DISPONIBLE);
    }

    private static String mensaje(RestClientResponseException ex) {
        try {
            Map<?, ?> cuerpo = ex.getResponseBodyAs(Map.class);
            Object m = cuerpo == null ? null : cuerpo.get("mensaje");
            return m instanceof String s && !s.isBlank() ? s : null;
        } catch (RuntimeException ignorada) {
            return null;
        }
    }

    private static String tokenActual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken jwt ? jwt.getToken().getTokenValue() : null;
    }
}
