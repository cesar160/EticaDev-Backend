package com.eticadev.activities;

import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest;
import com.eticadev.activities.port.LocalDemoActivityGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LocalDemoQuizTest {

    @Test
    void quizLocalTieneCuatroOpcionesDistintasYNoUsaRespuestasGenericas() throws Exception {
        ObjectMapper json = new ObjectMapper();
        var request = new GenerationRequest(ContextType.LECCION, GameType.QUIZ,
                List.of(UUID.randomUUID()),
                List.of("Las decisiones de software tienen consecuencias.",
                        "Es importante proteger los datos de las personas.",
                        "El equipo debe revisar el impacto de su trabajo."),
                5, "es-MX", 3);
        var draft = new LocalDemoActivityGenerator(json).generate(request);
        var preguntas = json.readTree(draft.publicContentJson()).path("questions");
        var respuestas = json.readTree(draft.answerKeyJson()).path("answers");

        assertEquals(5, preguntas.size());
        for (int i = 0; i < preguntas.size(); i++) {
            var opciones = preguntas.get(i).path("options");
            assertEquals(4, opciones.size());
            HashSet<String> textos = new HashSet<>();
            opciones.forEach(o -> textos.add(o.path("text").asText()));
            assertEquals(4, textos.size());
            assertEquals(i % 4, respuestas.get(i).asInt());
            assertFalse(preguntas.get(i).toString().contains("Sí, corresponde al contenido oficial"));
        }
    }
}
