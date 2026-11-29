package com.eticadev.legal.dto;

import java.time.Instant;
import java.util.UUID;

/** LegalDocument del OpenAPI. title es una etiqueta del tipo, no texto legal inventado. */
public record LegalDocumentResponse(
        UUID id,
        String type,
        String version,
        String title,
        String content,
        String sha256,
        Instant publishedAt
) {
}
