package com.eticadev.legal;

import com.eticadev.integration.PostgresSpringBaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Documentos legales publicados: sin borradores, sin textos inventados en producción. */
@AutoConfigureMockMvc
class LegalIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS_ACTIVOS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID TERMS_HISTORICOS = UUID.fromString("00000000-0000-4000-8000-000000000081");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void preparar() {
        jdbcTemplate.execute("TRUNCATE TABLE aceptaciones_legales, registros_privacidad, "
                + "versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertar(TERMS_ACTIVOS, "terminos", "v2", true);
        insertar(TERMS_HISTORICOS, "terminos", "v1", false);
        insertar(PRIVACY, "privacidad", "v1", true);
    }

    @Test
    void consultarVigenteDevuelveSoloLaVersionPublicada() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TERMS_ACTIVOS.toString()))
                .andExpect(jsonPath("$.type").value("TERMS"))
                .andExpect(jsonPath("$.version").value("v2"))
                .andExpect(jsonPath("$.sha256").value("0".repeat(64)))
                .andExpect(jsonPath("$.content").exists())
                .andExpect(jsonPath("$.publishedAt").exists());

        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "PRIVACY_NOTICE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PRIVACY_NOTICE"));
    }

    @Test
    void tipoInvalidoEs400YSinDocumentoVigenteEs404() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "OTRO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        jdbcTemplate.execute("UPDATE versiones_documentos_legales SET activo = false");
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void borradoresNuncaSeSirvenSinElFlagDeDesarrollo() throws Exception {
        UUID borrador = UUID.randomUUID();
        // Solo puede haber una version activa por tipo: se retira la publicable antes de poner el borrador.
        jdbcTemplate.execute("UPDATE versiones_documentos_legales SET activo = false "
                + "WHERE id = '" + TERMS_ACTIVOS + "'");
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                borrador, "terminos", "1.0.0-draft", "Borrador [[NOMBRE DEL RESPONSABLE]]",
                LegalDocumentIntegrity.sha256("Borrador [[NOMBRE DEL RESPONSABLE]]"));
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/legal/documents/{id}", borrador))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void documentosDemoTampocoSeSirvenSinElFlagDeDesarrollo() throws Exception {
        UUID demo = UUID.randomUUID();
        String contenido = "> **" + LegalPublicationConfig.AVISO_DEMO + "**\n\nTexto [[OPERADOR]]";
        jdbcTemplate.execute("UPDATE versiones_documentos_legales SET activo = false "
                + "WHERE id = '" + TERMS_ACTIVOS + "'");
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                demo, "terminos", "1.0.0-demo", contenido, LegalDocumentIntegrity.sha256(contenido));

        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/legal/documents/{id}", demo))
                .andExpect(status().isNotFound());
    }

    @Test
    void consultaPorIdDevuelveVersionHistoricaYDesconocidaEs404() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/{id}", TERMS_HISTORICOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TERMS_HISTORICOS.toString()))
                .andExpect(jsonPath("$.version").value("v1"));

        mockMvc.perform(get("/api/v1/legal/documents/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    private void insertar(UUID id, String tipo, String version, boolean activo) {
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), ?)",
                id, tipo, version, "Contenido de prueba " + tipo + " " + version, "0".repeat(64), activo);
    }
}
