package com.eticadev.privacy;

import com.eticadev.common.JwtSupport;
import com.eticadev.privacy.dto.PrivacyDtos.ConsentDecisionRequest;
import com.eticadev.privacy.dto.PrivacyDtos.ConsentList;
import com.eticadev.privacy.dto.PrivacyDtos.ConsentStatus;
import com.eticadev.privacy.dto.PrivacyDtos.PrivacyRecordList;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Constancias y consentimientos del OpenAPI v1. */
@RestController
@RequestMapping("/api/v1/users/me")
public class PrivacyController {

    private final PrivacyService service;

    public PrivacyController(PrivacyService service) {
        this.service = service;
    }

    @Operation(operationId = "listMyPrivacyRecords")
    @GetMapping("/privacy/records")
    public PrivacyRecordList records(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(defaultValue = "20") int limit) {
        return service.records(JwtSupport.userId(jwt), Math.max(1, Math.min(limit, 100)));
    }

    @Operation(operationId = "listMyConsents")
    @GetMapping("/consents")
    public ConsentList consents() {
        return service.consents();
    }

    @Operation(operationId = "decideMyConsent")
    @PutMapping("/consents/{purposeKey}")
    public ConsentStatus decidir(@PathVariable String purposeKey, @RequestBody ConsentDecisionRequest request) {
        return service.decidir(purposeKey, request.granted());
    }
}
