package com.eticadev.legal.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * LegalDocument del OpenAPI, ampliado con la clasificación del texto.
 * title es una etiqueta del tipo, no texto legal inventado. estado/avisoAcademico son metadatos
 * para que Web/Android muestren el aviso; no sustituyen al contenido del documento.
 */
public record LegalDocumentResponse(
        UUID id,
        String type,
        String version,
        String title,
        String content,
        String sha256,
        Instant publishedAt,
        String estado,
        String avisoAcademico
) {
}
