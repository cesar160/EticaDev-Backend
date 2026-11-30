package com.eticadev.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.UUID;

/** Convierte toda excepcion en el contrato ApiError {code, message, requestId, details?}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex, HttpServletRequest request) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.status())
                .header("X-Request-ID", requestId(request));
        ex.headers().forEach(builder::header);
        return builder.body(ApiError.of(ex.code(), ex.getMessage(), requestId(request)));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex,
                                                        HttpServletRequest request) {
        // El detalle SQL puede contener datos internos: solo se expone un codigo generico.
        log.warn("Conflicto de integridad requestId={}: {}", requestId(request), ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .header("X-Request-ID", requestId(request))
                .body(ApiError.of("CONFLICT", "La operación entra en conflicto con el estado actual.",
                        requestId(request)));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiError.FieldError> details = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldError)
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .header("X-Request-ID", requestId(request))
                .body(ApiError.withDetails("VALIDATION_ERROR", "La solicitud no es válida.",
                        requestId(request), details));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> handleBadRequest(Exception ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .header("X-Request-ID", requestId(request))
                .body(ApiError.of("VALIDATION_ERROR", "La solicitud no es válida.", requestId(request)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        // El mensaje al cliente es generico; el detalle queda en logs internos (sanitizados por el servidor).
        log.error("Error no controlado requestId={}", requestId(request), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .header("X-Request-ID", requestId(request))
                .body(ApiError.of("INTERNAL_ERROR", "Ocurrió un error inesperado.", requestId(request)));
    }

    private ApiError.FieldError toFieldError(FieldError error) {
        return new ApiError.FieldError(error.getField(), error.getDefaultMessage());
    }

    private String requestId(HttpServletRequest request) {
        String cabecera = request.getHeader("X-Request-ID");
        if (cabecera != null && !cabecera.isBlank()) {
            return cabecera;
        }
        return "req_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }
}
