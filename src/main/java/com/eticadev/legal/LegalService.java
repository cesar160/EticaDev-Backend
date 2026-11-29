package com.eticadev.legal;

import com.eticadev.common.ApiException;
import com.eticadev.legal.dto.LegalDocumentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Solo documentos publicados; la lectura del aviso nunca equivale a consentimiento. */
@Service
@Transactional(readOnly = true)
public class LegalService {

    private final LegalVersionRepository versions;

    public LegalService(LegalVersionRepository versions) {
        this.versions = versions;
    }

    public LegalDocumentResponse vigente(String tipo) {
        String tipoBD = switch (tipo == null ? "" : tipo) {
            case "TERMS" -> "terminos";
            case "PRIVACY_NOTICE" -> "privacidad";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "El tipo de documento no es válido.");
        };
        LegalVersionEntity version = versions.findByTipoDocumentoAndActivoTrue(tipoBD)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "No hay una versión publicada de ese documento."));
        return respuesta(version);
    }

    public LegalDocumentResponse porId(UUID id) {
        LegalVersionEntity version = versions.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Documento no encontrado."));
        return respuesta(version);
    }

    private LegalDocumentResponse respuesta(LegalVersionEntity version) {
        String tipo = "terminos".equals(version.tipoDocumento) ? "TERMS" : "PRIVACY_NOTICE";
        String titulo = "TERMS".equals(tipo) ? "Términos y Condiciones" : "Aviso de Privacidad";
        return new LegalDocumentResponse(version.id, tipo, version.versionDocumento, titulo,
                version.contenido, version.hashContenido, version.fechaPublicacion.toInstant());
    }
}
