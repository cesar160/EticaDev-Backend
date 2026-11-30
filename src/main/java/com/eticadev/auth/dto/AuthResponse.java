package com.eticadev.auth.dto;

/** AuthResponse del OpenAPI (refresh opaco; en Web solo lo recibe el BFF). */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        int expiresInSeconds,
        UserResponse user
) {
}
