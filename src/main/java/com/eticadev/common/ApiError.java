package com.eticadev.common;

import java.util.List;

/**
 * Formato unico de error del contrato OpenAPI v1 (components.schemas.ApiError).
 * additionalProperties=false: nunca se anaden trazas, secretos ni datos internos.
 */
public record ApiError(
        String code,
        String message,
        String requestId,
        List<FieldError> details
) {

    public static ApiError of(String code, String message, String requestId) {
        return new ApiError(code, message, requestId, null);
    }

    public static ApiError withDetails(String code, String message, String requestId, List<FieldError> details) {
        return new ApiError(code, message, requestId, details == null || details.isEmpty() ? null : details);
    }

    /** Detalle de validacion por campo, segun ApiError.details del contrato. */
    public record FieldError(String field, String reason) {
    }
}
