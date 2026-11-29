package com.eticadev.legal;

import com.eticadev.legal.dto.LegalDocumentResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** getCurrentLegalDocument y getPublishedLegalDocumentById (rutas públicas). */
@RestController
@RequestMapping("/api/v1/legal/documents")
public class LegalController {

    private final LegalService service;

    public LegalController(LegalService service) {
        this.service = service;
    }

    @Operation(operationId = "getCurrentLegalDocument")
    @GetMapping("/current")
    public LegalDocumentResponse vigente(@RequestParam("type") String type) {
        return service.vigente(type);
    }

    @Operation(operationId = "getPublishedLegalDocumentById")
    @GetMapping("/{documentId}")
    public LegalDocumentResponse porId(@PathVariable UUID documentId) {
        return service.porId(documentId);
    }
}
