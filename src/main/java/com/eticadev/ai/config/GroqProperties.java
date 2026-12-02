package com.eticadev.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propiedades tipadas para la integración con la API de Groq.
 * La clave real se inyecta exclusivamente por variable de entorno (GROQ_API_KEY).
 */
@ConfigurationProperties(prefix = "groq")
public record GroqProperties(
        String apiKey,
        String baseUrl,
        String model,
        int timeoutSeconds,
        int maxRetries
) {
}
