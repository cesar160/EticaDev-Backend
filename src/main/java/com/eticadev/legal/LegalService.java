package com.eticadev.legal;

import com.eticadev.common.ApiException;
import com.eticadev.legal.dto.LegalDocumentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Lectura de documentos legales con tres estados: BORRADOR, DEMO y PUBLICADO.
 *
 * <p>{@code activo=true} no implica aprobación jurídica. Los borradores y los ejemplos
 * académicos solo se sirven en desarrollo, con {@code allow-drafts} / {@code allow-demo}.
 * En producción, si falta cualquier dato de aprobación, la activación queda bloqueada
 * con HTTP 503 {@code LEGAL_NOT_PUBLISHED}. La lectura del aviso nunca equivale a consentimiento.</p>
 */
@Service
@Transactional(readOnly = true)
public class LegalService {

    private final LegalVersionRepository versions;
    private final LegalPublicationConfig publicacion;

    public LegalService(LegalVersionRepository versions, LegalPublicationConfig publicacion) {
        this.versions = versions;
        this.publicacion = publicacion;
    }

    public LegalDocumentResponse vigente(String tipo) {
        validarPublicacion();
        String tipoBD = switch (tipo == null ? "" : tipo) {
            case "TERMS" -> "terminos";
            case "PRIVACY_NOTICE" -> "privacidad";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "El tipo de documento no es válido.");
        };
        LegalVersionEntity version = versions.findByTipoDocumentoAndActivoTrue(tipoBD)
                .filter(this::servible)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "No hay una versión publicada de ese documento."));
        return respuesta(version);
    }

    public LegalDocumentResponse porId(UUID id) {
        validarPublicacion();
        LegalVersionEntity version = versions.findById(id)
                .filter(this::servible)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Documento no encontrado."));
        return respuesta(version);
    }

    /** Las versiones históricas publicadas siguen consultables por id. */
    private boolean servible(LegalVersionEntity version) {
        LegalDocumentStatus estado = LegalDocumentIntegrity.estado(version.contenido, version.versionDocumento);
        return switch (estado) {
            case DEMO -> publicacion.permitirDemo();
            case BORRADOR -> publicacion.permitirBorradores();
            case PUBLICADO -> true;
        };
    }

    private void validarPublicacion() {
        if (!publicacion.publicacionHabilitada()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LEGAL_NOT_PUBLISHED",
                    "Publicación legal bloqueada: faltan datos de aprobación "
                            + String.join(", ", publicacion.faltantes()) + ".");
        }
    }

    private LegalDocumentResponse respuesta(LegalVersionEntity version) {
        String tipo = "terminos".equals(version.tipoDocumento) ? "TERMS" : "PRIVACY_NOTICE";
        String titulo = "TERMS".equals(tipo) ? "Términos y Condiciones" : "Aviso de Privacidad";
        Instant publicado = version.fechaPublicacion == null ? null : version.fechaPublicacion.toInstant();
        LegalDocumentStatus estado = LegalDocumentIntegrity.estado(version.contenido, version.versionDocumento);
        String aviso = switch (estado) {
            case DEMO -> LegalPublicationConfig.AVISO_DEMO;
            case BORRADOR -> LegalPublicationConfig.AVISO_BORRADOR;
            case PUBLICADO -> null;
        };
        return new LegalDocumentResponse(version.id, tipo, version.versionDocumento, titulo,
                version.contenido, version.hashContenido, publicado, estado.name(), aviso);
    }
}
