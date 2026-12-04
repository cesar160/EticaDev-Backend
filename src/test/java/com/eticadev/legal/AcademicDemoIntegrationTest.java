package com.eticadev.legal;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.activities.port.LocalDemoActivityGenerator;
import com.eticadev.auth.dto.RegisterLegal;
import com.eticadev.auth.dto.RegisterRequest;
import com.eticadev.integration.PostgresSpringBaseTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** PostgreSQL efímero: nunca toca Railway ni usa datos personales. */
@AutoConfigureMockMvc
@ActiveProfiles(value = "academic-demo", inheritProfiles = false)
@TestPropertySource(properties = {
        "eticadev.demo.require-access-code=true",
        "eticadev.demo.access-code=codigo-sintetico-para-pruebas-123",
        "groq.api-key="
})
class AcademicDemoIntegrationTest extends PostgresSpringBaseTest {
    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String CODE = "codigo-sintetico-para-pruebas-123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ActivityGenerationPort generator;

    @BeforeEach
    void preparar() {
        jdbc.execute("TRUNCATE TABLE solicitudes_arco, eventos_solicitud_arco, registros_idempotencia, "
                + "sesiones_autenticacion, aceptaciones_legales, registros_privacidad, usuarios, "
                + "versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertar(TERMS, "terminos");
        insertar(PRIVACY, "privacidad");
    }

    @Test
    void documentosDemoYGeneradorLocalSinClaveGroq() throws Exception {
        assertInstanceOf(LocalDemoActivityGenerator.class, generator);
        for (String tipo : List.of("TERMS", "PRIVACY_NOTICE")) {
            mockMvc.perform(get("/api/v1/legal/documents/current").param("type", tipo))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("DEMO"))
                    .andExpect(jsonPath("$.version").value("1.0.0-demo"))
                    .andExpect(jsonPath("$.avisoAcademico").exists());
        }
    }

    @Test
    void codigoObligatorioYRegistroSoloConCuentaFicticia() throws Exception {
        String cuerpo = json.writeValueAsString(new RegisterRequest("Persona de prueba",
                "participante@example.com", 20, "ClaveFicticia2026!", new RegisterLegal(
                TERMS, true, PRIVACY, true, List.of())));
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEMO_ACCESS_DENIED"));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM usuarios", Long.class));

        mockMvc.perform(post("/api/v1/auth/register").header("X-Demo-Access-Code", CODE)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated());
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM aceptaciones_legales", Long.class));
        assertEquals(2L, jdbc.queryForObject("SELECT count(*) FROM registros_privacidad", Long.class));
    }

    private void insertar(UUID id, String tipo) {
        String texto = LegalPublicationConfig.AVISO_DEMO + "\n\nTexto ilustrativo [[NO_PUBLICAR]]";
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, '1.0.0-demo', ?, ?, now(), true)",
                id, tipo, texto, LegalDocumentIntegrity.sha256(texto));
    }
}
