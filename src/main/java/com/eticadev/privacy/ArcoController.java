package com.eticadev.privacy;

import com.eticadev.common.JwtSupport;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoList;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoReceipt;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoRequestCreate;
import com.eticadev.privacy.dto.PrivacyDtos.DeletionReceipt;
import com.eticadev.privacy.dto.PrivacyDtos.DeletionRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Derechos ARCO y cancelación desde perfil. */
@RestController
public class ArcoController {

    private final ArcoService service;

    public ArcoController(ArcoService service) {
        this.service = service;
    }

    @Operation(operationId = "createMyArcoRequest")
    @PostMapping("/api/v1/arco/requests")
    public ResponseEntity<ArcoReceipt> crear(@AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody ArcoRequestCreate request,
                                             @RequestHeader("Idempotency-Key") String clave) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(service.crear(JwtSupport.userId(jwt), request, clave));
    }

    @Operation(operationId = "listMyArcoRequests")
    @GetMapping("/api/v1/arco/requests")
    public ArcoList listar(@AuthenticationPrincipal Jwt jwt,
                           @RequestParam(defaultValue = "20") int limit) {
        return service.listar(JwtSupport.userId(jwt), Math.max(1, Math.min(limit, 100)));
    }

    @Operation(operationId = "getMyArcoRequest")
    @GetMapping("/api/v1/arco/requests/{requestId}")
    public ArcoReceipt obtener(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        return service.obtener(JwtSupport.userId(jwt), requestId);
    }

    @Operation(operationId = "requestAccountDeletion")
    @PostMapping("/api/v1/users/me/deletion-request")
    public ResponseEntity<DeletionReceipt> cancelar(@AuthenticationPrincipal Jwt jwt,
                                                    @Valid @RequestBody DeletionRequest request,
                                                    @RequestHeader("Idempotency-Key") String clave) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(service.solicitarCancelacion(JwtSupport.userId(jwt), request, clave));
    }
}
