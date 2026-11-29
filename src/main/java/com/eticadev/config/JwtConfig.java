package com.eticadev.config;

import io.jsonwebtoken.security.Keys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Clave HMAC de 256 bits y decoder del access JWT.
 * En local/test, si no hay ETICADEV_JWT_SECRET se genera una clave efimera en memoria:
 * nunca se escribe en codigo, logs ni archivos, y los tokens no sobreviven a un reinicio.
 * En produccion la clave es obligatoria.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    @Bean
    public SecretKey jwtSecretKey(JwtProperties properties, Environment environment) {
        String configurada = properties.getSecret();
        if (configurada == null || configurada.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("ETICADEV_JWT_SECRET es obligatorio en produccion");
            }
            byte[] generada = new byte[32];
            new SecureRandom().nextBytes(generada);
            return Keys.hmacShaKeyFor(generada);
        }
        byte[] clave = decodificar(configurada);
        if (clave.length < 32) {
            throw new IllegalArgumentException("ETICADEV_JWT_SECRET debe tener al menos 32 bytes");
        }
        return Keys.hmacShaKeyFor(clave);
    }

    @Bean
    public NimbusJwtDecoder jwtDecoder(SecretKey key, JwtProperties properties) {
        OAuth2TokenValidator<Jwt> audiencia = token -> token.getAudience().contains(properties.getAudience())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Audiencia del token no válida", null));
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.getIssuer()), audiencia);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(validator);
        return decoder;
    }

    private byte[] decodificar(String valor) {
        try {
            return Base64.getDecoder().decode(valor);
        } catch (IllegalArgumentException ex) {
            return valor.getBytes(StandardCharsets.UTF_8);
        }
    }
}
