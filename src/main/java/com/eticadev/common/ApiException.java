package com.eticadev.common;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Excepcion de dominio/API traducida por {@link GlobalExceptionHandler} a ApiError.
 * El mensaje debe ser seguro para el cliente: sin secretos ni detalles internos.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, String> headers;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    public ApiException(HttpStatus status, String code, String message, Map<String, String> headers) {
        super(message);
        this.status = status;
        this.code = code;
        this.headers = headers;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Map<String, String> headers() {
        return headers;
    }
}
