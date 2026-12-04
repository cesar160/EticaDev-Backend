package com.eticadev.content;

import com.eticadev.auth.dto.LoginRequest;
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
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Catálogo oficial v8, reglas y progreso calculado en servidor. */
@AutoConfigureMockMvc
class ContentIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "EjemploSeguro2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;

    private UUID nivel1;
    private UUID nivel2;
    private UUID leccion1;
    private UUID leccionNivel2;

    @BeforeEach
    void preparar() {
        jdbc.execute("TRUNCATE TABLE progreso_leccion, progreso_nivel, estado_energia, eventos_xp, "
                + "insignias_usuario, sesiones_evaluacion, intentos_evaluacion, usuarios, "
                + "versiones_documentos_legales, aceptaciones_legales, registros_privacidad, "
                + "sesiones_autenticacion RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                TERMS, "terminos", "v1", "Términos de prueba", "0".repeat(64));
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                PRIVACY, "privacidad", "v1", "Aviso de prueba", "0".repeat(64));

        List<UUID> niveles = jdbc.queryForList("SELECT id FROM niveles ORDER BY orden", UUID.class);
        assertEquals(4, niveles.size());
        nivel1 = niveles.get(0);
        nivel2 = niveles.get(1);
        leccion1 = jdbc.queryForObject(
                "SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion LIMIT 1", UUID.class, nivel1);
        leccionNivel2 = jdbc.queryForObject(
                "SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion LIMIT 1", UUID.class, nivel2);
        // Otros tests comparten el catálogo y cambian temporalmente el tipo de esta lección.
        jdbc.update("UPDATE lecciones SET tipo_actividad_final = 'QUIZ' WHERE id = ?", leccion1);
    }

    @Test
    void reglasSeSirvenSinTokenYSonLasConfirmadas() throws Exception {
        mockMvc.perform(get("/api/v1/app/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.levels").value(4))
                .andExpect(jsonPath("$.lessonsPerLevel").value(4))
                .andExpect(jsonPath("$.lessonAssessment.totalItems").value(5))
                .andExpect(jsonPath("$.lessonAssessment.minCorrect").value(4))
                .andExpect(jsonPath("$.levelChallenge.totalItems").value(8))
                .andExpect(jsonPath("$.levelChallenge.minCorrect").value(6))
                .andExpect(jsonPath("$.energy.max").value(4))
                .andExpect(jsonPath("$.energy.regenerateOneEverySeconds").value(21600))
                .andExpect(jsonPath("$.rewards.lessonFirstPassXp").value(100))
                .andExpect(jsonPath("$.rewards.challengeFirstPassXp").value(200))
                .andExpect(jsonPath("$.rewards.reviewFirstWinXp").value(20))
                .andExpect(jsonPath("$.ruleVersion").exists());
    }

    @Test
    void homeDeUsuarioNuevoMuestraNivelUnoYLeccionUno() throws Exception {
        String access = registrarYEntrar("contenido@ejemplo.com");
        String cuerpo = mockMvc.perform(get("/api/v1/home").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.name").value("Persona Ejemplo"))
                .andExpect(jsonPath("$.xp.totalXp").value(0))
                .andExpect(jsonPath("$.energy.current").value(4))
                .andExpect(jsonPath("$.currentLevel.order").value(1))
                .andExpect(jsonPath("$.currentLevel.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.nextLesson.position").value(1))
                .andExpect(jsonPath("$.nextLesson.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.recentBadges.length()").value(0))
                .andExpect(jsonPath("$.levelProgressPercent").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(cuerpo.contains("passwordHash"));
    }

    @Test
    void nivelesSeDesbloqueanSecuencialmenteConProgreso() throws Exception {
        String access = registrarYEntrar("niveles@ejemplo.com");
        mockMvc.perform(get("/api/v1/levels").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.items[1].status").value("LOCKED"));

        UUID usuarioId = jdbc.queryForObject("SELECT id FROM usuarios WHERE correo_normalizado = ?",
                UUID.class, "niveles@ejemplo.com");
        List<UUID> leccionesNivel1 = jdbc.queryForList(
                "SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion", UUID.class, nivel1);
        for (UUID leccion : leccionesNivel1) {
            jdbc.update("INSERT INTO progreso_leccion(id, usuario_id, leccion_id, estado, "
                            + "fecha_primera_aprobacion, mejor_puntaje) VALUES (?, ?, ?, 'aprobada', now(), 4)",
                    UUID.randomUUID(), usuarioId, leccion);
        }
        jdbc.update("INSERT INTO progreso_nivel(id, usuario_id, nivel_id, estado, fecha_aprobacion) "
                        + "VALUES (?, ?, ?, 'aprobado', now())", UUID.randomUUID(), usuarioId, nivel1);

        mockMvc.perform(get("/api/v1/levels").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[0].completedLessons").value(4))
                .andExpect(jsonPath("$.items[0].completionPercent").value(100))
                .andExpect(jsonPath("$.items[1].status").value("AVAILABLE"));

        mockMvc.perform(get("/api/v1/levels/{id}", nivel2).header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons.length()").value(4))
                .andExpect(jsonPath("$.challenge.available").value(false))
                .andExpect(jsonPath("$.challenge.totalQuestions").value(8));
    }

    @Test
    void leccionPublicadaDevuelveTresSeccionesYSinRespuestas() throws Exception {
        String access = registrarYEntrar("leccion@ejemplo.com");
        String cuerpo = mockMvc.perform(get("/api/v1/lessons/{id}", leccion1)
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections.length()").value(3))
                .andExpect(jsonPath("$.sections[0].type").value("CONCEPT"))
                .andExpect(jsonPath("$.sections[1].type").value("EXAMPLE"))
                .andExpect(jsonPath("$.sections[2].type").value("KEY_POINTS"))
                .andExpect(jsonPath("$.version.number").value(1))
                .andExpect(jsonPath("$.assessmentAvailable").value(true))
                .andExpect(jsonPath("$.activityType").value("QUIZ"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertNotNull(cuerpo);
        assertFalse(cuerpo.toLowerCase().contains("claves_respuesta"));
        assertFalse(cuerpo.toLowerCase().contains("answerkey"));
    }

    @Test
    void leccionBloqueadaNoEntregaContenido() throws Exception {
        String access = registrarYEntrar("bloqueada@ejemplo.com");
        mockMvc.perform(get("/api/v1/lessons/{id}", leccionNivel2)
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTENT_LOCKED"));
    }

    @Test
    void progresoSinIntentosEsCeroYConInsigniaRecienteLaMuestraEnHome() throws Exception {
        String access = registrarYEntrar("progreso@ejemplo.com");
        mockMvc.perform(get("/api/v1/users/me/progress").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedLessons").value(0))
                .andExpect(jsonPath("$.totalLessons").value(16))
                .andExpect(jsonPath("$.completedLevels").value(0))
                .andExpect(jsonPath("$.totalLevels").value(4))
                .andExpect(jsonPath("$.levels.length()").value(4));

        UUID usuarioId = jdbc.queryForObject("SELECT id FROM usuarios WHERE correo_normalizado = ?",
                UUID.class, "progreso@ejemplo.com");
        jdbc.update("INSERT INTO insignias_usuario(id, usuario_id, insignia_id, fecha_obtencion) "
                + "VALUES (?, ?, 'BDG_01', now())", UUID.randomUUID(), usuarioId);
        mockMvc.perform(get("/api/v1/home").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recentBadges.length()").value(1))
                .andExpect(jsonPath("$.recentBadges[0].id").value("BDG_01"))
                .andExpect(jsonPath("$.recentBadges[0].earned").value(true))
                .andExpect(jsonPath("$.xp.earnedBadgeCount").value(1));
    }

    private String registrarYEntrar(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("Persona Ejemplo", email, 20,
                                PASSWORD, new RegisterLegal(TERMS, true, PRIVACY, true, List.of())))))
                .andExpect(status().isCreated());
        var respuesta = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(respuesta.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("accessToken").asText();
    }
}
