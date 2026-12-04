package com.eticadev.legal;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.ai.generator.GroqActivityGenerator;
import com.eticadev.integration.PostgresSpringBaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** Comprueba resolución de beans con clave sintética; NO realiza llamadas a Groq. */
@ActiveProfiles(value = "academic-demo", inheritProfiles = false)
@TestPropertySource(properties = {
        "eticadev.demo.access-code=codigo-sintetico-para-pruebas-123",
        "groq.api-key=clave-sintetica-sin-valor"
})
class AcademicDemoGroqContextTest extends PostgresSpringBaseTest {
    @Autowired private ActivityGenerationPort generator;

    @Test
    void groqEsPrimarioSinConflictoConGeneradorDemo() {
        assertInstanceOf(GroqActivityGenerator.class, generator);
    }
}
