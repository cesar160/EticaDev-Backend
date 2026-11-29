package com.eticadev.gamification;

import com.eticadev.common.ApiException;
import com.eticadev.content.dto.HomeDtos.Badge;
import com.eticadev.content.dto.HomeDtos.EnergyStatus;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Saldo de energía, historial de XP y catálogo de insignias. */
@Service
public class GamificationService {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public GamificationService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record XpEvent(UUID id, String reason, int amount, Instant earnedAt) {
    }

    public record XpEventList(List<XpEvent> items, String nextCursor) {
    }

    public record BadgeList(List<Badge> items, int earnedCount, int total) {
    }

    public EnergyStatus energy(UUID usuarioId) {
        recargar(usuarioId);
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT energia_actual, proxima_recarga_en FROM estado_energia WHERE usuario_id = ?", usuarioId);
        int actual = filas.isEmpty() ? 4 : ((Number) filas.get(0).get("energia_actual")).intValue();
        Instant proxima = filas.isEmpty() || filas.get(0).get("proxima_recarga_en") == null ? null
                : ((Timestamp) filas.get(0).get("proxima_recarga_en")).toInstant();
        return new EnergyStatus(actual, 4, proxima, 21600, clock.instant());
    }

    public XpEventList xpEvents(UUID usuarioId, int limite) {
        List<XpEvent> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT id, tipo_recompensa, cantidad, fecha_otorgamiento FROM eventos_xp
                WHERE usuario_id = ? ORDER BY fecha_otorgamiento DESC LIMIT ?
                """, usuarioId, limite)) {
            String tipo = (String) fila.get("tipo_recompensa");
            String motivo = switch (tipo) {
                case "leccion" -> "LESSON_PASSED";
                case "desafio_nivel" -> "LEVEL_PASSED";
                case "repaso" -> "REVIEW_WON";
                default -> tipo.toUpperCase();
            };
            items.add(new XpEvent((UUID) fila.get("id"), motivo,
                    ((Number) fila.get("cantidad")).intValue(),
                    ((Timestamp) fila.get("fecha_otorgamiento")).toInstant()));
        }
        return new XpEventList(items, null);
    }

    public BadgeList badges(UUID usuarioId) {
        List<Badge> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT i.id, i.nombre, i.descripcion, i.icono, i.orden_visual, i.regla_desbloqueo,
                       iu.fecha_obtencion
                FROM insignias i LEFT JOIN insignias_usuario iu
                  ON iu.insignia_id = i.id AND iu.usuario_id = ?
                WHERE i.activa ORDER BY i.orden_visual
                """, usuarioId)) {
            Timestamp obtenida = (Timestamp) fila.get("fecha_obtencion");
            items.add(new Badge((String) fila.get("id"), (String) fila.get("nombre"),
                    (String) fila.get("descripcion"), (String) fila.get("icono"),
                    ((Number) fila.get("orden_visual")).intValue(), obtenida != null,
                    obtenida == null ? null : obtenida.toInstant(), (String) fila.get("regla_desbloqueo")));
        }
        int ganadas = (int) items.stream().filter(Badge::earned).count();
        return new BadgeList(items, ganadas, items.size());
    }

    public Badge badge(UUID usuarioId, String badgeId) {
        return badges(usuarioId).items().stream().filter(b -> b.id().equals(badgeId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Insignia no encontrada."));
    }

    /** Recarga diferida con el reloj del servidor; la funcion SQL ya bloquea la fila. */
    public void recargar(UUID usuarioId) {
        jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<Void>) connection -> {
            try (PreparedStatement ps = connection.prepareStatement("SELECT recargar_energia(?)")) {
                ps.setObject(1, usuarioId);
                ps.executeQuery().close();
            }
            return null;
        });
    }
}
