package com.eticadev.legal;

import com.eticadev.common.ApiException;
import com.eticadev.legal.dto.LegalDocumentResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Lectura de documentos legales.
 *
 * <p>En produccion solo se sirven versiones aprobadas: sin marcadores {@code [[...]]},
 * hash verificado y {@code activo=true}. Los borradores del paquete v1.0 (que aun contienen
 * marcadores y llevan sufijo {@code -draft}) se pueden exponer unicamente en desarrollo,
 * activando {@code eticadev.legal.allow-drafts=true}. El valor por defecto es {@code false}
 * y nunca se habilita en el perfil prod. La lectura del aviso nunca equivale a consentimiento.</p>
 */
@Service
@Transactional(readOnly = true)
public class LegalService {

    private final LegalVersionRepository versions;
    private final boolean permitirBorradores;

    public LegalService(LegalVersionRepository versions,
                        @Value("${eticadev.legal.allow-drafts:false}") boolean permitirBorradores) {
        this.versions = versions;
        this.permitirBorradores = permitirBorradores;
    }

    public LegalDocumentResponse vigente(String tipo) {
        String tipoBD = switch (tipo == null ? "" : tipo) {
            case "TERMS" -> "terminos";
            case "PRIVACY_NOTICE" -> "privacidad";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "El tipo de documento no es válido.");
        };
        LegalVersionEntity version = versions.findByTipoDocumentoAndActivoTrue(tipoBD)
                .filter(v -> servible(v))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "No hay una versión publicada de ese documento."));
        return respuesta(version);
    }

    public LegalDocumentResponse porId(UUID id) {
        LegalVersionEntity version = versions.findById(id)
                .filter(v -> servible(v))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Documento no encontrado."));
        return respuesta(version);
    }

    /** Los historicos publicados siempre son consultables; los borradores solo en desarrollo. */
    private boolean servible(LegalVersionEntity version) {
        return permitirBorradores
                || !LegalDocumentIntegrity.esBorrador(version.contenido, version.versionDocumento);
    }

    private LegalDocumentResponse respuesta(LegalVersionEntity version) {
        String tipo = "terminos".equals(version.tipoDocumento) ? "TERMS" : "PRIVACY_NOTICE";
        String titulo = "TERMS".equals(tipo) ? "Términos y Condiciones" : "Aviso de Privacidad";
        Instant publicado = version.fechaPublicacion == null ? null : version.fechaPublicacion.toInstant();
        return new LegalDocumentResponse(version.id, tipo, version.versionDocumento, titulo,
                version.contenido, version.hashContenido, publicado);
    }
}
