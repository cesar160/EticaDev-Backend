package com.eticadev.activities.port;

/** Fallo del proveedor o de su salida: nunca se penaliza al usuario por ello. */
public class GenerationException extends RuntimeException {

    public GenerationException(String message) {
        super(message);
    }

    public GenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
