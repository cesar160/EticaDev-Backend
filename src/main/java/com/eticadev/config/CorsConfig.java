package com.eticadev.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/** CORS se activa solo si el responsable define orígenes (variable de entorno en producción). */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${eticadev.cors.allowed-origins:}") String origenes) {
        List<String> permitidos = Arrays.stream(origenes.split(","))
                .map(String::trim).filter(s -> !s.isBlank()).toList();
        if (permitidos.isEmpty()) {
            return exchange -> null;
        }
        CorsConfiguration configuracion = new CorsConfiguration();
        configuracion.setAllowedOrigins(permitidos);
        configuracion.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
        configuracion.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key",
                "X-Client-Platform", "X-Request-ID"));
        configuracion.setExposedHeaders(List.of("X-Request-ID", "Retry-After"));
        configuracion.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", configuracion);
        return fuente;
    }
}
