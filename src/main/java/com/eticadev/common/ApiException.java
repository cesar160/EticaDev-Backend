package com.eticadev.common;

import org.springframework.http.HttpStatus;

/**
 * Excepcion de dominio/API traducida por {@link GlobalExceptionHandler} a ApiError.
 * El mensaje debe ser seguro para el cliente: sin secretos ni detalles internos.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
