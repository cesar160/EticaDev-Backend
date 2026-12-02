package com.eticadev.auth;

import com.eticadev.auth.dto.LoginRequest;
import com.eticadev.auth.dto.RefreshRequest;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contrato de autenticacion ejecutado contra PostgreSQL real. */
@AutoConfigureMockMvc
class AuthIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "EjemploSeguro2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenService tokenService;

    @BeforeEach
    void preparar() {
        jdbcTemplate.execute("TRUNCATE TABLE sesiones_autenticacion, aceptaciones_legales, "
                + "registros_privacidad, usuarios, versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertarLegal(TERMS, "terminos", "v1");
        insertarLegal(PRIVACY, "privacidad", "v1");
    }

    @Test
    void registroMayorDeEdadCreaEvidenciaLegalYPasswordHasheada() throws Exception {
        MvcResult resultado = registrar("Persona@Ejemplo.COM");

        assertEquals(201, resultado.getResponse().getStatus());
        String texto = cuerpo(resultado);
        assertTrue(texto.contains("\"email\":\"Persona@Ejemplo.COM\""));
        assertFalse(texto.contains("password"));
        assertEquals(1, cuenta("usuarios"));
        assertEquals(1, cuenta("aceptaciones_legales"));
        assertEquals(2, cuenta("registros_privacidad"));

        String hash = jdbcTemplate.queryForObject("SELECT password_hash FROM usuarios", String.class);
        assertNotEquals(PASSWORD, hash);
        assertTrue(hash.startsWith("$argon2"));
        assertTrue(passwordEncoder.matches(PASSWORD, hash));
        assertEquals("persona@ejemplo.com",
                jdbcTemplate.queryForObject("SELECT correo_normalizado FROM usuarios", String.class));
    }

    @Test
    void registroRechazaMenorDeEdad() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registro("menor@ejemplo.com", 17))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals(0, cuenta("usuarios"));
    }

    @Test
    void registroRechazaVersionLegalObsoletaOTipoIncorrecto() throws Exception {
        registrar("legal1@ejemplo.com"); // otro correo para cada caso

        RegisterRequest conVersionInexistente = new RegisterRequest("Persona Ejemplo", "legal2@ejemplo.com", 20,
                PASSWORD, new RegisterLegal(UUID.randomUUID(), true, PRIVACY, true, List.of()));
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(conVersionInexistente)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_LEGAL_DOCUMENT"));

        RegisterRequest tipoIncorrecto = new RegisterRequest("Persona Ejemplo", "legal3@ejemplo.com", 20,
                PASSWORD, new RegisterLegal(TERMS, true, TERMS, true, List.of()));
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tipoIncorrecto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_LEGAL_DOCUMENT"));
    }

    @Test
    void registroRechazaCorreoDuplicadoTrasNormalizar() throws Exception {
        registrar("Duplicado@Ejemplo.com");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registro("DUPLICADO@ejemplo.COM", 22))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        assertEquals(1, cuenta("usuarios"));
    }

    @Test
    void registroRechazaConsentimientosOpcionalesNoDefinidos() throws Exception {
        RegisterRequest request = new RegisterRequest("Persona Ejemplo", "consent@ejemplo.com", 20, PASSWORD,
                new RegisterLegal(TERMS, true, PRIVACY, true,
                        List.of(new com.eticadev.auth.dto.OptionalConsentDecision("publicidad", true))));
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals(0, cuenta("usuarios"));
    }

    @Test
    void loginIncorrectoNoEnumeraCuentas() throws Exception {
        registrar("credenciales@ejemplo.com");
        String mensajeCuenta = mensajeError(login("credenciales@ejemplo.com", "ContrasenaIncorrecta1!"));
        String mensajeAjena = mensajeError(login("noexiste@ejemplo.com", "ContrasenaIncorrecta1!"));
        assertEquals("Credenciales inválidas.", mensajeCuenta);
        assertEquals(mensajeCuenta, mensajeAjena);
    }

    @Test
    void loginCorrectoEntregaJwtYRefreshOpaco() throws Exception {
        registrar("login@ejemplo.com");
        MvcResult resultado = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("login@ejemplo.com", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.user.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.user").exists())
                .andReturn();
        var json = objectMapper.readTree(cuerpo(resultado));
        assertEquals(3, json.get("accessToken").asText().split("\\.").length);
        assertTrue(json.get("refreshToken").asText().length() >= 32);
        assertFalse(cuerpo(resultado).contains("passwordHash"));
        assertEquals(1, cuenta("sesiones_autenticacion"));
    }

    @Test
    void refreshRotaTokenYLaReutilizacionRevocaTodaLaFamilia() throws Exception {
        registrar("rotacion@ejemplo.com");
        String refreshUno = token(login("rotacion@ejemplo.com", PASSWORD), "refreshToken");

        MvcResult rotado = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refreshUno))))
                .andExpect(status().isOk())
                .andReturn();
        String refreshDos = token(rotado, "refreshToken");
        assertNotEquals(refreshUno, refreshDos);

        String motivo = jdbcTemplate.queryForObject(
                "SELECT motivo_revocacion FROM sesiones_autenticacion WHERE refresh_token_hash = ?",
                String.class, tokenService.hashRefreshToken(refreshUno));
        assertEquals("rotacion", motivo);
        assertEquals(2, cuenta("sesiones_autenticacion"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refreshUno))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        Long activas = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM sesiones_autenticacion WHERE fecha_revocacion IS NULL", Long.class);
        assertEquals(0L, activas);
    }

    @Test
    void refreshExpiradoEsRechazado() throws Exception {
        registrar("expirado@ejemplo.com");
        String refresh = token(login("expirado@ejemplo.com", PASSWORD), "refreshToken");
        jdbcTemplate.execute("UPDATE sesiones_autenticacion SET fecha_expiracion = now() - interval '1 hour'");
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refresh))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void logoutRevocaLaSesionDelTokenYEsIdempotente() throws Exception {
        registrar("logout@ejemplo.com");
        String access = token(login("logout@ejemplo.com", PASSWORD), "accessToken");

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());
        Long activas = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM sesiones_autenticacion WHERE fecha_revocacion IS NULL", Long.class);
        assertEquals(0L, activas);

        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * DEL-08 (caracterización): el access JWT es stateless y no consulta estado de cuenta.
     * Revocar refresh o restringir la cuenta NO invalida de inmediato un JWT ya emitido:
     * sigue siendo válido hasta expirar (15 min) en rutas sin guard propio.
     * Sí se bloquean login/refresh y las rutas de UserService, que consultan estado.
     */
    @Test
    void accessJwtEmitidoSigueVigenteHastaExpirarTrasRestringirLaCuenta() throws Exception {
        registrar("jwt-residual@ejemplo.com");
        String access = token(login("jwt-residual@ejemplo.com", PASSWORD), "accessToken");
        jdbcTemplate.execute("UPDATE usuarios SET estado_cuenta = 'restringida'");

        mockMvc.perform(get("/api/v1/badges").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RESTRICTED"));
    }

    @Test
    void cuentaRestringidaNoPuedeIniciarSesion() throws Exception {
        registrar("restringida@ejemplo.com");
        jdbcTemplate.execute("UPDATE usuarios SET estado_cuenta = 'restringida'");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("restringida@ejemplo.com", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RESTRICTED"));
    }

    @Test
    void credencialesFallidasRepetidasDevuelven429ConRetryAfter() throws Exception {
        String correo = "limite-" + UUID.randomUUID() + "@ejemplo.com";
        for (int i = 0; i < 5; i++) {
            assertEquals(401, login(correo, "ContrasenaIncorrecta1!").getResponse().getStatus());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(correo, "ContrasenaIncorrecta1!"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(header().exists("Retry-After"));
    }

    private MvcResult registrar(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registro(email, 20))))
                .andReturn();
    }

    private MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andReturn();
    }

    private RegisterRequest registro(String email, int edad) {
        return new RegisterRequest("Persona Ejemplo", email, edad, PASSWORD,
                new RegisterLegal(TERMS, true, PRIVACY, true, List.of()));
    }

    private void insertarLegal(UUID id, String tipo, String version) {
        jdbcTemplate.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, version, "Contenido de prueba " + tipo, "0".repeat(64));
    }

    private long cuenta(String tabla) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tabla, Long.class);
    }

    private String cuerpo(MvcResult resultado) throws Exception {
        // MockMvc usa ISO-8859-1 por defecto; el cuerpo real es UTF-8.
        return resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String mensajeError(MvcResult resultado) throws Exception {
        return objectMapper.readTree(cuerpo(resultado)).get("message").asText();
    }

    private String token(MvcResult resultado, String nombre) throws Exception {
        return objectMapper.readTree(cuerpo(resultado)).get(nombre).asText();
    }

}
