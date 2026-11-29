package com.eticadev.users;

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
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Perfil y password ejecutados contra PostgreSQL real con JWT real. */
@AutoConfigureMockMvc
class UserIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "EjemploSeguro2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void preparar() {
        jdbcTemplate.execute("TRUNCATE TABLE sesiones_autenticacion, aceptaciones_legales, "
                + "registros_privacidad, usuarios, versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertarLegal(TERMS, "terminos", true);
        insertarLegal(PRIVACY, "privacidad", true);
    }

    @Test
    void perfilRequiereTokenYDevuelveSoloLosDatosDelTitular() throws Exception {
        registrar("perfil@ejemplo.com");
        String access = token(login("perfil@ejemplo.com", PASSWORD), "accessToken");

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
        String cuerpo = mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("perfil@ejemplo.com"))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(cuerpo.contains("passwordHash"));
        assertFalse(cuerpo.contains("refreshToken"));
    }

    @Test
    void nombreSePuedeEditarPeroCorreoNo() throws Exception {
        registrar("edicion@ejemplo.com");
        String access = token(login("edicion@ejemplo.com", PASSWORD), "accessToken");

        mockMvc.perform(patch("/api/v1/users/me").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nuevo Nombre\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nuevo Nombre"));
        assertEquals("Nuevo Nombre", jdbcTemplate.queryForObject("SELECT nombre FROM usuarios", String.class));

        mockMvc.perform(patch("/api/v1/users/me").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"otro@ejemplo.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals("edicion@ejemplo.com",
                jdbcTemplate.queryForObject("SELECT correo_normalizado FROM usuarios", String.class));
    }

    @Test
    void cambioDePasswordVerificaActualRevocaSesionesYPermiteNuevoLogin() throws Exception {
        registrar("password@ejemplo.com");
        String access = token(login("password@ejemplo.com", PASSWORD), "accessToken");

        mockMvc.perform(put("/api/v1/users/me/password").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.eticadev.users.dto.ChangePasswordRequest(PASSWORD, "NuevaContrasena2026!"))))
                .andExpect(status().isNoContent());

        Long activas = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM sesiones_autenticacion WHERE fecha_revocacion IS NULL", Long.class);
        assertEquals(0L, activas);
        assertEquals("cambio_password", jdbcTemplate.queryForObject(
                "SELECT motivo_revocacion FROM sesiones_autenticacion LIMIT 1", String.class));

        assertEquals(401, login("password@ejemplo.com", PASSWORD).getResponse().getStatus());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("password@ejemplo.com", "NuevaContrasena2026!"))))
                .andExpect(status().isOk());
    }

    @Test
    void passwordIncorrectoEs401YTrasCincoFallos429() throws Exception {
        registrar("limite@ejemplo.com");
        String access = token(login("limite@ejemplo.com", PASSWORD), "accessToken");
        String cuerpo = "{\"currentPassword\":\"Incorrecta2026!\",\"newPassword\":\"OtraContrasena2026!\"}";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(put("/api/v1/users/me/password").header("Authorization", "Bearer " + access)
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
        mockMvc.perform(put("/api/v1/users/me/password").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void cuentaRestringidaNoPuedeConsultarPerfil() throws Exception {
        registrar("bloqueada@ejemplo.com");
        String access = token(login("bloqueada@ejemplo.com", PASSWORD), "accessToken");
        jdbcTemplate.execute("UPDATE usuarios SET estado_cuenta = 'restringida'");
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RESTRICTED"));
    }

    @Test
    void usuarioANoVeDatosDeUsuarioB() throws Exception {
        registrar("usuarioa@ejemplo.com");
        registrar("usuariob@ejemplo.com");
        String accessA = token(login("usuarioa@ejemplo.com", PASSWORD), "accessToken");
        String respuesta = mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(respuesta.contains("usuarioa@ejemplo.com"));
        assertFalse(respuesta.contains("usuariob@ejemplo.com"));
    }

    private void registrar(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("Persona Ejemplo", email, 20,
                                PASSWORD, new RegisterLegal(TERMS, true, PRIVACY, true, List.of())))))
                .andExpect(status().isCreated());
    }

    private MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andReturn();
    }

    private String token(MvcResult resultado, String nombre) throws Exception {
        return objectMapper.readTree(resultado.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get(nombre).asText();
    }

    private void insertarLegal(UUID id, String tipo, boolean activo) {
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), ?)",
                id, tipo, "v1", "Contenido de prueba " + tipo, "0".repeat(64), activo);
    }
}
