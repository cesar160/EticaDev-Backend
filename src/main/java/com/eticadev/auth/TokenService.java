package com.eticadev.auth;

import com.eticadev.config.JwtProperties;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

/** Emite access JWT (15 min) y refresh opacos de 256 bits; solo guarda el hash del refresh. */
@Service
public class TokenService {

    private final SecretKey key;
    private final JwtProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TokenService(SecretKey key, JwtProperties properties, Clock clock) {
        this.key = key;
        this.properties = properties;
        this.clock = clock;
    }

    public String issueAccessToken(UUID userId, UUID sessionId) {
        Instant ahora = clock.instant();
        return Jwts.builder()
                .issuer(properties.getIssuer())
                .audience().add(properties.getAudience()).and()
                .subject(userId.toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(properties.getAccessMinutes() * 60)))
                .claim("sid", sessionId.toString())
                .signWith(key)
                .compact();
    }

    public int expiresInSeconds() {
        return (int) (properties.getAccessMinutes() * 60);
    }

    /** Token de evaluación de un solo uso: jti único, usuario, variante, ámbito y caducidad. */
    public String issueAssessmentToken(UUID userId, UUID jti, UUID variantId, String scope,
                                       UUID resourceId, Instant expira) {
        Instant ahora = clock.instant();
        return Jwts.builder()
                .issuer(properties.getIssuer())
                .audience().add(properties.getAudience()).and()
                .subject(userId.toString())
                .id(jti.toString())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(expira))
                .claim("variantId", variantId.toString())
                .claim("scope", scope)
                .claim("resourceId", resourceId.toString())
                .signWith(key)
                .compact();
    }

    public String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRefreshToken(String refreshToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(refreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no disponible", ex);
        }
    }
}
