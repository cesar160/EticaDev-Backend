package com.eticadev.activities.port;

import java.util.List;
import java.util.UUID;

/**
 * Puerto interno del Integrante 3 hacia el generador del Integrante 2.
 * No es el cliente Groq: el adaptador concreto (paquete ai/) se conectara mas adelante
 * sin que este modulo conozca credenciales ni prompts.
 */
public interface ActivityGenerationPort {

    GenerationDraft generate(GenerationRequest request);

    enum ContextType {
        LECCION, DESAFIO_NIVEL, REPASO
    }

    enum GameType {
        QUIZ, SOPA, AHORCADO
    }

    /** Sin correo, nombre, id de usuario ni progreso: solo contenido educativo aprobado. */
    record GenerationRequest(
            ContextType contextType,
            GameType gameType,
            List<UUID> contentVersionIds,
            List<String> approvedEducationalContent,
            int itemCount,
            String locale,
            int schemaVersion
    ) {
    }

    /** publicContent se muestra al usuario; answerKey permanece solo en el servidor. */
    record GenerationDraft(
            String publicContentJson,
            String answerKeyJson,
            List<UUID> sourceVersionIds,
            int schemaVersion,
            String modelId
    ) {
    }
}
