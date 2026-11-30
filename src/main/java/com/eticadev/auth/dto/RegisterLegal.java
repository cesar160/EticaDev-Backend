package com.eticadev.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = false)
public record RegisterLegal(
        @NotNull UUID termsVersionId,
        @AssertTrue boolean termsAccepted,
        @NotNull UUID privacyNoticeVersionId,
        @AssertTrue boolean privacyNoticeAcknowledged,
        List<@Valid OptionalConsentDecision> optionalConsents
) {
}
