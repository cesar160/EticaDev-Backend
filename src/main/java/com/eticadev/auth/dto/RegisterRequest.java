package com.eticadev.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** RegisterRequest del OpenAPI: additionalProperties=false. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record RegisterRequest(
        @NotBlank @Size(min = 2, max = 120) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @Min(18) @Max(120) int age,
        @NotBlank @Size(min = 12, max = 128) String password,
        @NotNull @Valid RegisterLegal legal
) {
}
