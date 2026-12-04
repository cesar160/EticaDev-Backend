package com.eticadev.activities.port;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Adaptador provisional mientras el Integrante 2 no entregue com.eticadev.ai.
 * La aplicacion arranca y los modulos independientes funcionan; la generacion
 * real devuelve error controlado (503) en lugar de inventar contenido.
 */
@Component
@Profile("!local & !academic-demo")
public class UnavailableActivityGenerator implements ActivityGenerationPort {

    @Override
    public GenerationDraft generate(GenerationRequest request) {
        throw new GenerationException("Generador de actividades no disponible todavía.");
    }
}
