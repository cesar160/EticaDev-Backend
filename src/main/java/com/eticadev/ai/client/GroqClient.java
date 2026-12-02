package com.eticadev.ai.client;

import com.eticadev.ai.config.GroqProperties;
import com.eticadev.ai.exception.AiGenerationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Cliente HTTP hacia la API de Groq con salidas estructuradas (json_schema strict),
 * reintentos acotados para 429/5xx/timeouts y registro libre de PII o secretos.
 */
@Component
public class GroqClient {

    private static final Logger log = LoggerFactory.getLogger(GroqClient.class);
    private static final long MAX_RETRY_WAIT_MS = 5_000L;

    private final RestClient restClient;
    private final GroqProperties properties;
    private final ObjectMapper objectMapper;

    public GroqClient(RestClient groqRestClient, GroqProperties properties, ObjectMapper objectMapper) {
        this.restClient = groqRestClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public JsonNode sendChatCompletion(String systemPrompt, String userMessage, String schemaName, JsonNode jsonSchema) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new AiGenerationException("GROQ_API_KEY no configurada en el servidor.");
        }

        Map<String, Object> requestBody = Map.of(
                "model", properties.model(),
                "temperature", 0.2,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userMessage)
                ),
                "response_format", Map.of(
                        "type", "json_schema",
                        "json_schema", Map.of(
                                "name", schemaName,
                                "strict", true,
                                "schema", jsonSchema
                        )
                )
        );

        int maxRetries = Math.max(0, properties.maxRetries());
        long startNanos = System.nanoTime();

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                String rawResponse = restClient.post()
                        .uri("/chat/completions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class);

                JsonNode parsed = extractContentJson(rawResponse);
                long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                log.info("Groq completion ok model={} schema={} attempt={} durationMs={}",
                        properties.model(), schemaName, attempt + 1, elapsedMs);
                return parsed;

            } catch (HttpClientErrorException ex) {
                int status = ex.getStatusCode().value();
                if (status == HttpStatus.TOO_MANY_REQUESTS.value() && attempt < maxRetries) {
                    long waitMs = resolveRetryAfterMs(ex.getResponseHeaders(), attempt);
                    log.warn("Groq rate limit (429) model={} attempt={} retryInMs={}",
                            properties.model(), attempt + 1, waitMs);
                    sleepQuietly(waitMs);
                    continue;
                }
                log.warn("Groq client error status={} model={} attempt={}",
                        status, properties.model(), attempt + 1);
                throw new AiGenerationException("Error de cliente al invocar Groq (HTTP " + status + ").", ex);

            } catch (HttpServerErrorException | ResourceAccessException ex) {
                if (attempt < maxRetries) {
                    long waitMs = Math.min(MAX_RETRY_WAIT_MS, 250L * (1L << attempt));
                    log.warn("Groq transient error model={} attempt={} retryInMs={} type={}",
                            properties.model(), attempt + 1, waitMs, ex.getClass().getSimpleName());
                    sleepQuietly(waitMs);
                    continue;
                }
                log.error("Groq unavailable after retries model={} attempts={} type={}",
                        properties.model(), attempt + 1, ex.getClass().getSimpleName());
                throw new AiGenerationException("Fallo de disponibilidad o timeout con Groq.", ex);
            }
        }

        throw new AiGenerationException("No se pudo obtener respuesta válida de Groq.");
    }

    private JsonNode extractContentJson(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new AiGenerationException("Respuesta vacía de la API de Groq.");
        }
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new AiGenerationException("La respuesta de Groq no contiene choices.");
            }
            String content = choices.get(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new AiGenerationException("El campo message.content de Groq está vacío.");
            }
            return objectMapper.readTree(content);
        } catch (IOException ex) {
            throw new AiGenerationException("JSON inválido devuelto por Groq.", ex);
        }
    }

    private long resolveRetryAfterMs(HttpHeaders headers, int attempt) {
        if (headers != null) {
            String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
            if (retryAfter != null && !retryAfter.isBlank()) {
                try {
                    long seconds = Long.parseLong(retryAfter.trim());
                    return Math.min(MAX_RETRY_WAIT_MS, Math.max(250L, seconds * 1000L));
                } catch (NumberFormatException ignored) {
                    // Si viene en formato fecha HTTP o inválido, se usa backoff acotado.
                }
            }
        }
        return Math.min(MAX_RETRY_WAIT_MS, 500L * (1L << attempt));
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AiGenerationException("Espera de reintento con Groq interrumpida.", ex);
        }
    }
}
