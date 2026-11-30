package com.eticadev.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propiedades del access JWT. El secret viene de ETICADEV_JWT_SECRET (nunca del código). */
@ConfigurationProperties(prefix = "eticadev.jwt")
public class JwtProperties {

    private String secret;
    private String issuer = "eticadev-backend";
    private String audience = "eticadev-app";
    private long accessMinutes = 15;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public long getAccessMinutes() {
        return accessMinutes;
    }

    public void setAccessMinutes(long accessMinutes) {
        this.accessMinutes = accessMinutes;
    }
}
