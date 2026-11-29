package com.eticadev.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = false)
public record OptionalConsentDecision(
        @NotBlank @Size(max = 80) String purposeKey,
        boolean granted
) {
}
