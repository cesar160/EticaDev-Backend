package com.eticadev.auth.dto;

import java.time.Instant;
import java.util.UUID;

/** User del OpenAPI: nunca expone password_hash, tokens ni datos de otras cuentas. */
public record UserResponse(
        UUID id,
        String name,
        String email,
        int age,
        String accountStatus,
        Instant createdAt,
        Instant updatedAt
) {
}
