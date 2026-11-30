package com.eticadev.privacy;

import com.eticadev.common.ApiException;
import com.eticadev.common.IdempotencyStore;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoList;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoReceipt;
import com.eticadev.privacy.dto.PrivacyDtos.ArcoRequestCreate;
import com.eticadev.privacy.dto.PrivacyDtos.DeletionReceipt;
import com.eticadev.users.UserEntity;
import com.eticadev.users.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Registro de solicitudes ARCO y cancelación desde perfil. Los plazos son valores técnicos
 * configurables, no compromisos legales; la supresión efectiva requiere resolución y política real.
 */
@Service
public class ArcoService {

    private static final Map<String, String> DERECHOS = Map.of(
            "ACCESS", "acceso", "RECTIFICATION", "rectificacion",
            "CANCELLATION", "cancelacion", "OBJECTION", "oposicion");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;
    private final IdempotencyStore idem;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final int diasRespuesta;

    public ArcoService(JdbcTemplate jdbc, ObjectMapper json, Clock clock, IdempotencyStore idem,
                       UserRepository users, PasswordEncoder encoder,
                       @Value("${eticadev.arco.response-days:0}") int diasRespuesta) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
        this.idem = idem;
        this.users = users;
        this.encoder = encoder;
        this.diasRespuesta = diasRespuesta;
    }

    @Transactional
    public ArcoReceipt crear(UUID usuarioId, ArcoRequestCreate request, String clave) {
        if (request.right() == null || !DERECHOS.containsKey(request.right())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Derecho ARCO no válido.");
        }
        String carga = "arco:" + request.right() + ":" + request.reasonCode();
        String previo = idem.resultadoPrevio(usuarioId, "crear_arco", clave, carga);
        if (previo != null) {
            return leer(previo, ArcoReceipt.class);
        }
        ArcoReceipt recibo = registrar(usuarioId, request.right(), "ejercicio_arco");
        idem.guardar(usuarioId, "crear_arco", clave, carga, 202, escribir(recibo));
        return recibo;
    }

    @Transactional
    public DeletionReceipt solicitarCancelacion(UUID usuarioId,
                                                com.eticadev.privacy.dto.PrivacyDtos.DeletionRequest request,
                                                String clave) {
        UserEntity usuario = users.findById(usuarioId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesión inválida."));
        if (!encoder.matches(request.currentPassword(), usuario.passwordHash)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "La contraseña actual no es correcta.");
        }
        if (!request.acknowledgedConsequences()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Debe confirmar las consecuencias de la solicitud.");
        }
        String carga = "eliminar_cuenta:" + clave;
        String previo = idem.resultadoPrevio(usuarioId, "eliminar_cuenta", clave, carga);
        if (previo != null) {
            return leer(previo, DeletionReceipt.class);
        }
        ArcoReceipt recibo = registrar(usuarioId, "CANCELLATION", "eliminar_cuenta_perfil");
        DeletionReceipt respuesta = new DeletionReceipt(recibo.requestId(), recibo.folio(), "RECEIVED",
                recibo.receivedAt(), "Solicitud recibida. El análisis y la resolución siguen el procedimiento ARCO.",
                "Canal verificado por el responsable del tratamiento.");
        idem.guardar(usuarioId, "eliminar_cuenta", clave, carga, 202, escribir(respuesta));
        return respuesta;
    }

    public ArcoList listar(UUID usuarioId, int limite) {
        List<ArcoReceipt> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT * FROM solicitudes_arco WHERE usuario_id = ?
                ORDER BY fecha_solicitud DESC LIMIT ?
                """, usuarioId, limite)) {
            items.add(mapear(fila));
        }
        return new ArcoList(items, null);
    }

    public ArcoReceipt obtener(UUID usuarioId, UUID requestId) {
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT * FROM solicitudes_arco WHERE id = ? AND usuario_id = ?", requestId, usuarioId);
        if (filas.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Solicitud no encontrada.");
        }
        return mapear(filas.get(0));
    }

    private ArcoReceipt registrar(UUID usuarioId, String right, String origen) {
        Instant ahora = clock.instant();
        UUID id = UUID.randomUUID();
        UUID folio = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO solicitudes_arco (id, folio, usuario_id, tipo_derecho, estado, canal,
                    origen_solicitud, fecha_solicitud, fecha_limite_respuesta)
                VALUES (?, ?, ?, ?, 'recibida', 'app', ?, ?, ?)
                """, id, folio, usuarioId, DERECHOS.get(right), origen,
                OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)),
                OffsetDateTime.from(ahora.plus(java.time.Duration.ofDays(diasRespuesta)).atOffset(ZoneOffset.UTC)));
        jdbc.update("""
                INSERT INTO eventos_solicitud_arco (id, solicitud_id, tipo_evento, actor_tipo)
                VALUES (?, ?, 'recibida', 'usuario')
                """, UUID.randomUUID(), id);
        return new ArcoReceipt(id, folio, right, "RECEIVED", ahora,
                ahora.plus(java.time.Duration.ofDays(diasRespuesta)), null, null, null);
    }

    private ArcoReceipt mapear(Map<String, Object> fila) {
        String derecho = invertir((String) fila.get("tipo_derecho"));
        return new ArcoReceipt((UUID) fila.get("id"), (UUID) fila.get("folio"), derecho,
                estadoApi((String) fila.get("estado")),
                ((Timestamp) fila.get("fecha_solicitud")).toInstant(),
                ((Timestamp) fila.get("fecha_limite_respuesta")).toInstant(),
                fila.get("fecha_limite_ejecucion") == null ? null
                        : ((Timestamp) fila.get("fecha_limite_ejecucion")).toInstant(),
                fila.get("fecha_cierre") == null ? null : ((Timestamp) fila.get("fecha_cierre")).toInstant(),
                (String) fila.get("codigo_resolucion"));
    }

    private String invertir(String derecho) {
        return DERECHOS.entrySet().stream().filter(e -> e.getValue().equals(derecho))
                .map(Map.Entry::getKey).findFirst().orElse("ACCESS");
    }

    private String estadoApi(String estado) {
        return switch (estado) {
            case "revision" -> "IN_REVIEW";
            case "procedente" -> "APPROVED";
            case "improcedente" -> "DENIED";
            case "bloqueo" -> "BLOCKED";
            case "ejecutada" -> "EXECUTED";
            case "cerrada" -> "CLOSED";
            default -> "RECEIVED";
        };
    }

    private <T> T leer(String texto, Class<T> tipo) {
        try {
            return json.readValue(texto, tipo);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Respuesta inválida.");
        }
    }

    private String escribir(Object valor) {
        try {
            return json.writeValueAsString(valor);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "No se pudo guardar.");
        }
    }
}
