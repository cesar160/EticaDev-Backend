package com.eticadev.content;

import com.eticadev.common.ApiException;
import com.eticadev.content.dto.CatalogDtos.ChallengeSummary;
import com.eticadev.content.dto.CatalogDtos.LevelDetail;
import com.eticadev.content.dto.CatalogDtos.LevelList;
import com.eticadev.content.dto.CatalogDtos.LevelSummary;
import com.eticadev.content.dto.CatalogDtos.LessonSummary;
import com.eticadev.content.dto.HomeDtos.Badge;
import com.eticadev.content.dto.HomeDtos.EnergyStatus;
import com.eticadev.content.dto.HomeDtos.HomeResponse;
import com.eticadev.content.dto.HomeDtos.HomeUser;
import com.eticadev.content.dto.HomeDtos.XpSummary;
import com.eticadev.content.dto.LessonDtos.ContentVersion;
import com.eticadev.content.dto.LessonDtos.LessonDetail;
import com.eticadev.content.dto.LessonDtos.LessonSection;
import com.eticadev.content.dto.ProgressOverviewResponse;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Catalogo vigente y progreso calculado en servidor. El contenido se lee de la version vigente
 * (FK compuesta leccion/version); nunca se expone una variante de IA ni claves de respuesta.
 */
@Service
@Transactional(readOnly = true)
public class ContentService {

    private static final int MAX_ENERGIA = 4;
    private static final int SEGUNDOS_RECARGA = 21600;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ContentService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public LevelList listLevels(UUID usuarioId) {
        List<Nivel> niveles = niveles(usuarioId);
        return new LevelList(niveles.stream().map(n -> aLevelSummary(n, niveles)).toList());
    }

    public LevelDetail levelDetail(UUID usuarioId, UUID levelId) {
        List<Nivel> niveles = niveles(usuarioId);
        Nivel nivel = niveles.stream().filter(n -> n.id.equals(levelId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Nivel no encontrado."));
        LevelSummary resumen = aLevelSummary(nivel, niveles);
        List<LessonSummary> lecciones = lecciones(usuarioId, levelId).stream()
                .map(l -> aLessonSummary(l, "AVAILABLE".equals(resumen.status())))
                .toList();
        boolean completa = "COMPLETED".equals(resumen.status());
        boolean disponible = !"LOCKED".equals(resumen.status()) && lecciones.stream()
                .allMatch(l -> "COMPLETED".equals(l.status()));
        ChallengeSummary reto = new ChallengeSummary(disponible, completa, 8, 6, 200, "BDG_02");
        return new LevelDetail(resumen, lecciones, reto);
    }

    public LessonDetail lessonDetail(UUID usuarioId, UUID lessonId) {
        List<Map<String, Object>> filas = jdbc.query("""
                SELECT l.id, l.nivel_id, l.posicion, l.titulo, l.tipo_actividad_final,
                       vl.id AS version_id, vl.numero_version, vl.fecha_publicacion,
                       vl.concepto->'pantalla'->>'titulo' AS titulo_concepto,
                       vl.concepto->'pantalla'->>'texto' AS texto_concepto,
                       vl.ejemplo->'pantalla'->>'titulo' AS titulo_ejemplo,
                       vl.ejemplo->'pantalla'->>'texto' AS texto_ejemplo,
                       vl.puntos_clave->'pantalla'->>'titulo' AS titulo_reflexion,
                       vl.puntos_clave->'pantalla'->>'texto' AS texto_reflexion,
                       vl.puntos_clave->'pantalla'->>'mensaje_clave' AS mensaje_clave,
                       vl.concepto->>'duracion_estimada_minutos' AS minutos,
                       pl.fecha_primera_aprobacion IS NOT NULL AS aprobada
                FROM lecciones l
                LEFT JOIN versiones_leccion vl ON vl.id = l.version_vigente_id AND vl.leccion_id = l.id
                LEFT JOIN progreso_leccion pl ON pl.leccion_id = l.id AND pl.usuario_id = ?
                WHERE l.id = ? AND l.activo
                """, (rs, i) -> {
            Map<String, Object> fila = new HashMap<>();
            for (int c = 1; c <= rs.getMetaData().getColumnCount(); c++) {
                fila.put(rs.getMetaData().getColumnLabel(c).toLowerCase(), rs.getObject(c));
            }
            return fila;
        }, usuarioId, lessonId);
        if (filas.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Lección no encontrada.");
        }
        Map<String, Object> fila = filas.get(0);
        UUID versionId = (UUID) fila.get("version_id");
        if (versionId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTENT_NOT_PUBLISHED",
                    "La lección aún no tiene contenido publicado.");
        }

        List<Nivel> niveles = niveles(usuarioId);
        Nivel nivel = niveles.stream().filter(n -> n.id.equals(fila.get("nivel_id"))).findFirst().orElse(null);
        List<LessonSummary> hermanas = nivel == null ? List.of()
                : lecciones(usuarioId, nivel.id).stream()
                        .map(l -> aLessonSummary(l, !"LOCKED".equals(aLevelSummary(nivel, niveles).status())))
                        .toList();
        LessonSummary propia = hermanas.stream().filter(l -> l.id().equals(lessonId)).findFirst().orElse(null);
        String status = propia == null ? "LOCKED" : propia.status();
        if ("LOCKED".equals(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTENT_LOCKED",
                    "Debes completar las lecciones previas.");
        }

        List<LessonSection> secciones = new ArrayList<>();
        secciones.add(seccion(1, "CONCEPT", texto(fila, "titulo_concepto", "Concepto"),
                texto(fila, "texto_concepto"), List.of()));
        secciones.add(seccion(2, "EXAMPLE", texto(fila, "titulo_ejemplo", "Ejemplo"),
                texto(fila, "texto_ejemplo"), List.of()));
        String mensaje = texto(fila, "mensaje_clave");
        secciones.add(seccion(3, "KEY_POINTS", texto(fila, "titulo_reflexion", "Puntos clave"),
                texto(fila, "texto_reflexion"), mensaje.isBlank() ? List.of() : List.of(mensaje)));

        ContentVersion version = new ContentVersion(versionId, entero(fila.get("numero_version")),
                instante(fila.get("fecha_publicacion")));
        return new LessonDetail(lessonId, (UUID) fila.get("nivel_id"), (String) fila.get("titulo"),
                entero(fila.get("posicion")), status, entero(fila.get("minutos")), version,
                secciones, !"LOCKED".equals(status), actividad(fila.get("tipo_actividad_final")));
    }

    public HomeResponse home(UUID usuarioId) {
        String nombre = jdbc.queryForObject("SELECT nombre FROM usuarios WHERE id = ?", String.class, usuarioId);
        if (nombre == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesión inválida.");
        }
        Instant ahora = clock.instant();

        int xp = jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM eventos_xp WHERE usuario_id = ?",
                Integer.class, usuarioId);
        int insignias = jdbc.queryForObject("SELECT count(*) FROM insignias_usuario WHERE usuario_id = ?",
                Integer.class, usuarioId);
        int leccionesCompletadas = jdbc.queryForObject(
                "SELECT count(*) FROM progreso_leccion WHERE usuario_id = ? AND fecha_primera_aprobacion IS NOT NULL",
                Integer.class, usuarioId);

        List<Nivel> niveles = niveles(usuarioId);
        LevelSummary actual = niveles.stream()
                .map(n -> aLevelSummary(n, niveles))
                .filter(s -> !"COMPLETED".equals(s.status())).findFirst()
                .orElse(niveles.isEmpty() ? null : aLevelSummary(niveles.get(niveles.size() - 1), niveles));
        LessonSummary siguiente = null;
        for (Nivel n : niveles) {
            boolean desbloqueado = !"LOCKED".equals(aLevelSummary(n, niveles).status());
            siguiente = lecciones(usuarioId, n.id).stream()
                    .map(l -> aLessonSummary(l, desbloqueado))
                    .filter(l -> "AVAILABLE".equals(l.status()))
                    .findFirst().orElse(null);
            if (siguiente != null) {
                break;
            }
        }

        List<Map<String, Object>> energia = jdbc.queryForList(
                "SELECT energia_actual, proxima_recarga_en FROM estado_energia WHERE usuario_id = ?", usuarioId);
        int actualEnergia = energia.isEmpty() ? MAX_ENERGIA
                : ((Number) energia.get(0).get("energia_actual")).intValue();
        Instant proxima = energia.isEmpty() || energia.get(0).get("proxima_recarga_en") == null ? null
                : instante(energia.get(0).get("proxima_recarga_en"));

        List<Badge> recientes = jdbc.query("""
                SELECT i.id, i.nombre, i.descripcion, i.icono, i.orden_visual,
                       i.regla_desbloqueo, iu.fecha_obtencion
                FROM insignias_usuario iu JOIN insignias i ON i.id = iu.insignia_id
                WHERE iu.usuario_id = ? ORDER BY iu.fecha_obtencion DESC LIMIT 3
                """, (rs, i) -> new Badge(rs.getString("id"), rs.getString("nombre"),
                rs.getString("descripcion"), rs.getString("icono"), rs.getInt("orden_visual"),
                true, rs.getTimestamp("fecha_obtencion").toInstant(), rs.getString("regla_desbloqueo")),
                usuarioId);

        return new HomeResponse(new HomeUser(nombre),
                new XpSummary(xp, insignias, leccionesCompletadas),
                new EnergyStatus(actualEnergia, MAX_ENERGIA, proxima, SEGUNDOS_RECARGA, ahora),
                actual, siguiente, recientes,
                actual == null ? 0 : actual.completionPercent(), ahora);
    }

    public ProgressOverviewResponse progress(UUID usuarioId) {
        List<LevelSummary> niveles = listLevels(usuarioId).items();
        int completadas = (int) niveles.stream().filter(n -> "COMPLETED".equals(n.status())).count();
        Timestamp ultima = jdbc.queryForObject(
                "SELECT max(fecha_primera_aprobacion) FROM progreso_leccion WHERE usuario_id = ?",
                Timestamp.class, usuarioId);
        return new ProgressOverviewResponse(
                niveles.stream().mapToInt(LevelSummary::completedLessons).sum(), 16,
                completadas, 4, niveles, ultima == null ? null : ultima.toInstant());
    }

    private List<Nivel> niveles(UUID usuarioId) {
        List<Nivel> rows = jdbc.query("""
                SELECT n.id, n.orden, n.titulo, n.descripcion,
                       COALESCE(pl.completadas, 0) AS completadas,
                       COALESCE(pn.aprobado, false) AS aprobado
                FROM niveles n
                LEFT JOIN (
                    SELECT l.nivel_id, count(*) AS completadas
                    FROM lecciones l JOIN progreso_leccion p
                      ON p.leccion_id = l.id AND p.usuario_id = ?
                    WHERE p.fecha_primera_aprobacion IS NOT NULL GROUP BY l.nivel_id
                ) pl ON pl.nivel_id = n.id
                LEFT JOIN (
                    SELECT nivel_id, true AS aprobado FROM progreso_nivel
                    WHERE usuario_id = ? AND fecha_aprobacion IS NOT NULL
                ) pn ON pn.nivel_id = n.id
                WHERE n.activo ORDER BY n.orden
                """, (rs, i) -> new Nivel((UUID) rs.getObject("id"), rs.getInt("orden"),
                rs.getString("titulo"), rs.getString("descripcion"), rs.getInt("completadas"),
                rs.getBoolean("aprobado")), usuarioId, usuarioId);
        rows.sort(Comparator.comparingInt(Nivel::orden));
        return rows;
    }

    private List<Leccion> lecciones(UUID usuarioId, UUID nivelId) {
        List<Leccion> rows = jdbc.query("""
                SELECT l.id, l.nivel_id, l.posicion, l.titulo, l.tipo_actividad_final,
                       l.version_vigente_id,
                       COALESCE((vl.concepto->>'duracion_estimada_minutos')::int, 5) AS minutos,
                       (pl.fecha_primera_aprobacion IS NOT NULL) AS aprobada
                FROM lecciones l
                LEFT JOIN versiones_leccion vl ON vl.id = l.version_vigente_id AND vl.leccion_id = l.id
                LEFT JOIN progreso_leccion pl ON pl.leccion_id = l.id AND pl.usuario_id = ?
                WHERE l.nivel_id = ? AND l.activo ORDER BY l.posicion
                """, (rs, i) -> new Leccion((UUID) rs.getObject("id"), (UUID) rs.getObject("nivel_id"),
                rs.getInt("posicion"), rs.getString("titulo"), rs.getString("tipo_actividad_final"),
                (UUID) rs.getObject("version_vigente_id"), rs.getInt("minutos"), rs.getBoolean("aprobada"),
                usuarioId),
                usuarioId, nivelId);
        rows.sort(Comparator.comparingInt(Leccion::posicion));
        return rows;
    }

    private LevelSummary aLevelSummary(Nivel nivel, boolean anteriorAprobado) {
        return new LevelSummary(nivel.id, nivel.orden, nivel.titulo, nivel.descripcion,
                status(nivel, anteriorAprobado), Math.min(4, nivel.completadas), 4,
                Math.min(100, nivel.completadas * 25));
    }

    private String status(Nivel nivel, boolean anteriorAprobado) {
        if (nivel.aprobado) {
            return "COMPLETED";
        }
        return nivel.orden == 1 || anteriorAprobado ? "AVAILABLE" : "LOCKED";
    }

    private LevelSummary aLevelSummary(Nivel nivel, List<Nivel> todos) {
        boolean anterior = todos.stream().anyMatch(n -> n.orden == nivel.orden - 1 && n.aprobado);
        return aLevelSummary(nivel, anterior);
    }

    private LessonSummary aLessonSummary(Leccion leccion, boolean nivelDesbloqueado) {
        String status;
        if (leccion.aprobada) {
            status = "COMPLETED";
        } else if (!nivelDesbloqueado || (leccion.posicion > 1
                && !leccionAnteriorAprobada(leccion))) {
            status = "LOCKED";
        } else {
            status = "AVAILABLE";
        }
        return new LessonSummary(leccion.id, leccion.nivelId, leccion.posicion, leccion.titulo, status,
                leccion.minutos, actividad(leccion.tipoActividad), 100);
    }

    private boolean leccionAnteriorAprobada(Leccion leccion) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM progreso_leccion WHERE usuario_id = ? AND leccion_id IN ("
                        + "SELECT id FROM lecciones WHERE nivel_id = ? AND posicion = ?) "
                        + "AND fecha_primera_aprobacion IS NOT NULL)",
                Boolean.class, leccion.usuarioId, leccion.nivelId, leccion.posicion - 1));
    }

    private LessonSection seccion(int posicion, String tipo, String titulo, String body, List<String> bullets) {
        return new LessonSection(posicion, tipo, titulo, body == null ? "" : body, bullets);
    }

    private String texto(Map<String, Object> fila, String clave) {
        Object valor = fila.get(clave);
        return valor == null ? "" : valor.toString();
    }

    private String texto(Map<String, Object> fila, String clave, String porDefecto) {
        String valor = texto(fila, clave);
        return valor.isBlank() ? porDefecto : valor;
    }

    private int entero(Object valor) {
        if (valor == null) {
            return 0;
        }
        if (valor instanceof Number numero) {
            return numero.intValue();
        }
        return Integer.parseInt(valor.toString());
    }

    private Instant instante(Object valor) {
        return valor == null ? null : ((Timestamp) valor).toInstant();
    }

    private String actividad(Object valor) {
        String tipo = valor == null ? "" : valor.toString().toUpperCase();
        if (tipo.contains("SOPA")) {
            return "WORD_SEARCH";
        }
        if (tipo.contains("AHORCADO")) {
            return "HANGMAN";
        }
        return "QUIZ";
    }

    private record Nivel(UUID id, int orden, String titulo, String descripcion, int completadas,
                         boolean aprobado) {
    }

    private record Leccion(UUID id, UUID nivelId, int posicion, String titulo, String tipoActividad,
                           UUID versionId, int minutos, boolean aprobada, UUID usuarioId) {
    }
}
