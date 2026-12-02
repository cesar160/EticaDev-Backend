package com.eticadev.ai.exception;

/**
 * Excepción de dominio para fallos en la generación o validación de actividades con IA.
 */
public class AiGenerationException extends RuntimeException {

    public AiGenerationException(String message) {
        super(message);
    }

    public AiGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
