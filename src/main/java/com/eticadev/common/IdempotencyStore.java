package com.eticadev.common;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Resultados publicos guardados por (usuario, operacion, clave) con huella de la peticion. */
@Component
public class IdempotencyStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public IdempotencyStore(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Devuelve el resultado guardado si la huella coincide; 409 si la misma clave tiene otra carga. */
    public String resultadoPrevio(UUID usuarioId, String operacion, String clave, String carga) {
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT huella_solicitud, codigo_http, resultado_publico FROM registros_idempotencia "
                        + "WHERE usuario_id = ? AND operacion = ? AND clave = ?",
                usuarioId, operacion, clave);
        if (filas.isEmpty()) {
            return null;
        }
        Map<String, Object> fila = filas.get(0);
        if (!huella(carga).equals(fila.get("huella_solicitud"))) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                    "La clave de idempotencia ya se usó con otra solicitud.");
        }
        Object resultado = fila.get("resultado_publico");
        return resultado == null ? null : resultado.toString();
    }

    public void guardar(UUID usuarioId, String operacion, String clave, String carga,
                        int codigoHttp, String resultadoPublico) {
        OffsetDateTime ahora = OffsetDateTime.from(clock.instant().atOffset(ZoneOffset.UTC));
        try {
            jdbc.update("INSERT INTO registros_idempotencia (id, usuario_id, operacion, clave, "
                            + "huella_solicitud, estado, codigo_http, resultado_publico, fecha_creacion, "
                            + "fecha_expiracion) VALUES (?, ?, ?, ?, ?, 'completada', ?, CAST(? AS jsonb), ?, ?)",
                    UUID.randomUUID(), usuarioId, operacion, clave, huella(carga), codigoHttp,
                    resultadoPublico, ahora, ahora.plus(java.time.Duration.ofDays(7)));
        } catch (DuplicateKeyException ex) {
            // Otra peticion concurrente gano: se valida la huella antes de devolver cualquier resultado.
            resultadoPrevio(usuarioId, operacion, clave, carga);
        }
    }

    public String huella(String carga) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(carga.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no disponible", ex);
        }
    }
}
