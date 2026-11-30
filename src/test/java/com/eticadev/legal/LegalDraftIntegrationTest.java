package com.eticadev.legal;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Desarrollo: el paquete v1.0 sigue siendo borrador (marcadores [[...]]), pero se puede
 * usar para probar la API con eticadev.legal.allow-drafts=true. Nunca se habilita en prod.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "eticadev.legal.allow-drafts=true")
class LegalDraftIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void preparar() {
        jdbcTemplate.execute("TRUNCATE TABLE sesiones_autenticacion, aceptaciones_legales, "
                + "registros_privacidad, usuarios, versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertarBorrador(TERMS, "terminos", "Términos borrador [[OPERADOR]]");
        insertarBorrador(PRIVACY, "privacidad", "Aviso borrador [[CORREO ARCO REAL]]");
    }

    @Test
    void conFlagActivoElBorradorSePuedeLeer() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TERMS.toString()))
                .andExpect(jsonPath("$.version").value("1.0.0-draft"))
                .andExpect(jsonPath("$.content").value("Términos borrador [[OPERADOR]]"));

        mockMvc.perform(get("/api/v1/legal/documents/{id}", PRIVACY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0-draft"));
    }

    @Test
    void conFlagActivoElRegistroAceptaElBorradorYDejaEvidencia() throws Exception {
        RegisterRequest registro = new RegisterRequest("Persona Ejemplo", "borrador@ejemplo.com", 20,
                "EjemploSeguro2026!", new RegisterLegal(TERMS, true, PRIVACY, true, List.of()));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registro)))
                .andExpect(status().isCreated());

        assertEquals(1, cuenta("aceptaciones_legales"));
        assertEquals(2, cuenta("registros_privacidad"));
        assertEquals(TERMS.toString(), jdbcTemplate.queryForObject(
                "SELECT documento_version_id::text FROM aceptaciones_legales", String.class));
    }

    private void insertarBorrador(UUID id, String tipo, String contenido) {
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "1.0.0-draft", contenido, LegalDocumentIntegrity.sha256(contenido));
    }

    private long cuenta(String tabla) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tabla, Long.class);
    }
}
