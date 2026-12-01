package com.ecocompra.inventario.seguridad;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.ecocompra.inventario.api.InventarioDtos.ErrorRespuesta;
import tools.jackson.databind.ObjectMapper;

/**
 * El servicio valida el mismo JWT que emite el backend principal (HS256, emisor ecocompra-tech,
 * audiencia ecocompra-api). El backend principal reenvía el token del usuario en cada llamada.
 */
@Configuration
public class SeguridadConfig {

    @Bean
    SecretKey claveJwt(@Value("${security.jwt.secret}") String secreto) {
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET requiere al menos 32 bytes");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey clave) {
        var decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        var audiencia = new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains("ecocompra-api"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("ecocompra-tech"), audiencia));
        return decoder;
    }

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http, ObjectMapper mapper) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(roles);
        http.csrf(csrf -> csrf.disable()) // API Bearer sin cookies.
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(f -> f.disable()).httpBasic(b -> b.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/inventario/estado", "/error").permitAll()
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/inventario/**").hasAnyRole("ADMIN", "VENDEDOR")
                .anyRequest().denyAll())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> escribir(mapper, req, res, 401, "Unauthorized",
                        "Se requiere un token JWT valido y vigente."))
                .accessDeniedHandler((req, res, ex) -> escribir(mapper, req, res, 403, "Forbidden",
                        "Operacion no permitida en el servicio de inventario.")))
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(convertidor))
                .authenticationEntryPoint((req, res, ex) -> escribir(mapper, req, res, 401, "Unauthorized",
                        "Token JWT invalido o vencido.")));
        return http.build();
    }

    private static void escribir(ObjectMapper mapper, HttpServletRequest req, HttpServletResponse res,
                                 int status, String error, String mensaje) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(res.getWriter(), new ErrorRespuesta(LocalDateTime.now(), status, error, mensaje,
                req.getRequestURI()));
    }
}
