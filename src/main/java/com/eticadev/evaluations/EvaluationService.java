package com.eticadev.evaluations;

import com.eticadev.activities.VariantService;
import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.auth.TokenService;
import com.eticadev.common.ApiException;
import com.eticadev.common.IdempotencyStore;
import com.eticadev.content.dto.HomeDtos.EnergyStatus;
import com.eticadev.content.dto.LessonDtos.ContentVersion;
import com.eticadev.evaluations.dto.EvaluationDtos.ActivityScope;
import com.eticadev.evaluations.dto.EvaluationDtos.AssessmentResult;
import com.eticadev.evaluations.dto.EvaluationDtos.AssessmentSession;
import com.eticadev.evaluations.dto.EvaluationDtos.AttemptList;
import com.eticadev.evaluations.dto.EvaluationDtos.AttemptSummary;
import com.eticadev.evaluations.dto.EvaluationDtos.HangmanReveal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Preparacion de sesiones y cierre atomico de intentos. La calificacion, la energia
 * y las recompensas se deciden aqui, nunca en el cliente ni en el proveedor de IA.
 */
@Service
public class EvaluationService {

    private static final int MINUTOS_SESION = 30;
    private static final String LESSON = "LESSON";
    private static final String CHALLENGE = "LEVEL_CHALLENGE";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;
    private final VariantService variants;
    private final TokenService tokens;
    private final JwtDecoder decoder;
    private final IdempotencyStore idem;

    public EvaluationService(JdbcTemplate jdbc, ObjectMapper json, Clock clock, VariantService variants,
                             TokenService tokens, JwtDecoder decoder, IdempotencyStore idem) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
        this.variants = variants;
        this.tokens = tokens;
        this.decoder = decoder;
        this.idem = idem;
    }

    @Transactional
    public AssessmentSession prepareLesson(UUID usuarioId, UUID leccionId, String clave) {
        Map<String, Object> leccion = jdbc.queryForMap("""
                SELECT l.id, l.nivel_id, l.tipo_actividad_final, l.version_vigente_id
                FROM lecciones l WHERE l.id = ? AND l.activo
                """, leccionId);
        UUID versionId = (UUID) leccion.get("version_vigente_id");
        if (versionId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTENT_NOT_PUBLISHED", "Lección sin contenido vigente.");
        }
        int posicion = jdbc.queryForObject("SELECT posicion FROM lecciones WHERE id = ?",
                Integer.class, leccionId);
        if (posicion > 1) {
            long previasAprobadas = jdbc.queryForObject("""
                    SELECT count(*) FROM progreso_leccion pl JOIN lecciones l ON l.id = pl.leccion_id
                    WHERE pl.usuario_id = ? AND l.nivel_id = ? AND l.posicion < ?
                      AND pl.fecha_primera_aprobacion IS NOT NULL
                    """, Long.class, usuarioId, leccion.get("nivel_id"), posicion);
            if (previasAprobadas < posicion - 1) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTENT_LOCKED", "Completa las lecciones previas.");
            }
        }
        GameType juego = juego((String) leccion.get("tipo_actividad_final"));
        int total = switch (juego) {
            case QUIZ -> 5;
            case SOPA -> 6;
            case AHORCADO -> 5;
        };
        return preparar(usuarioId, "preparar_leccion", clave, leccionId,
                ContextType.LECCION, LESSON, juego, List.of(versionId), total, 4, 100);
    }

    @Transactional
    public AssessmentSession prepareChallenge(UUID usuarioId, UUID nivelId, String clave) {
        List<UUID> versiones = jdbc.queryForList("""
                SELECT vl.id FROM lecciones l JOIN versiones_leccion vl
                  ON vl.id = l.version_vigente_id AND vl.leccion_id = l.id
                WHERE l.nivel_id = ? AND l.activo ORDER BY l.posicion
                """, UUID.class, nivelId);
        long aprobadas = jdbc.queryForObject("""
                SELECT count(*) FROM progreso_leccion pl JOIN lecciones l ON l.id = pl.leccion_id
                WHERE pl.usuario_id = ? AND l.nivel_id = ? AND pl.fecha_primera_aprobacion IS NOT NULL
                """, Long.class, usuarioId, nivelId);
        if (versiones.size() != 4 || aprobadas < 4) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTENT_LOCKED", "Completa las cuatro lecciones del nivel.");
        }
        return preparar(usuarioId, "preparar_desafio", clave, nivelId,
                ContextType.DESAFIO_NIVEL, CHALLENGE, GameType.QUIZ, versiones, 8, 6, 200);
    }

    private AssessmentSession preparar(UUID usuarioId, String operacion, String clave, UUID recursoId,
                                       ContextType contexto, String scope, GameType juego,
                                       List<UUID> versiones, int total, int minimo, int xp) {
        String carga = operacion + ":" + recursoId + ":" + juego + ":" + total;
        String previo = idem.resultadoPrevio(usuarioId, operacion, clave, carga);
        if (previo != null) {
            return leer(previo, AssessmentSession.class);
        }

        recargarEnergia(usuarioId);
        int energia = energiaActual(usuarioId);
        if (energia <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ENERGY", "Sin energía para iniciar la evaluación.");
        }
        jdbc.update("INSERT INTO estado_energia (usuario_id) VALUES (?) ON CONFLICT DO NOTHING", usuarioId);

        var variante = variants.obtener(contexto, juego, contexto == ContextType.LECCION ? recursoId : recursoId,
                versiones, total);
        Instant ahora = clock.instant();
        Instant expira = ahora.plus(java.time.Duration.ofMinutes(MINUTOS_SESION));
        UUID jti = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sesiones_evaluacion (id, usuario_id, variante_id, leccion_id, nivel_id,
                    token_jti, estado, fecha_inicio, fecha_expiracion, clave_preparacion)
                VALUES (?, ?, ?, ?, ?, ?, 'preparada', ?, ?, ?)
                """, UUID.randomUUID(), usuarioId, variante.id(),
                contexto == ContextType.LECCION ? recursoId : null,
                contexto == ContextType.DESAFIO_NIVEL ? recursoId : null,
                jti, OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)),
                OffsetDateTime.from(expira.atOffset(ZoneOffset.UTC)), clave);

        List<ContentVersion> fuentes = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT vl.id, vl.numero_version, vl.fecha_publicacion
                FROM variantes_fuentes vf JOIN versiones_leccion vl ON vl.id = vf.version_leccion_id
                WHERE vf.variante_id = ? ORDER BY vl.numero_version
                """, variante.id())) {
            fuentes.add(new ContentVersion((UUID) fila.get("id"), ((Number) fila.get("numero_version")).intValue(),
                    ((Timestamp) fila.get("fecha_publicacion")).toInstant()));
        }
        JsonNode contenidoPublico = leer(variante.publicContentJson(), JsonNode.class);
        if (juego == GameType.AHORCADO && contenidoPublico.isObject()) {
            ((ObjectNode) contenidoPublico).remove("terms");
        }
        AssessmentSession respuesta = new AssessmentSession(
                tokens.issueAssessmentToken(usuarioId, jti, variante.id(), scope, recursoId, expira),
                variante.id(), new ActivityScope(scope, recursoId), fuentes,
                contenidoPublico, total, minimo, xp, 0, expira);
        idem.guardar(usuarioId, operacion, clave, carga, 201, escribir(respuesta));
        return respuesta;
    }

    @Transactional
    public AssessmentResult enviar(UUID usuarioId, String token, List<JsonNode> respuestas, String clave) {
        if (respuestas == null || respuestas.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Debe enviar respuestas.");
        }
        String carga = "evaluar:" + escribir(respuestas);
        String previo = idem.resultadoPrevio(usuarioId, "evaluar", clave, carga);
        if (previo != null) {
            return leer(previo, AssessmentResult.class);
        }

        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        if (!usuarioId.toString().equals(jwt.getSubject()) || jwt.getId() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        List<Map<String, Object>> sesiones = jdbc.queryForList("""
                SELECT * FROM sesiones_evaluacion WHERE token_jti = ? FOR UPDATE
                """, UUID.fromString(jwt.getId()));
        if (sesiones.isEmpty() || !usuarioId.equals(sesiones.get(0).get("usuario_id"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        Map<String, Object> sesion = sesiones.get(0);
        if (!"preparada".equals(sesion.get("estado"))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ALREADY_CONSUMED", "La sesión ya fue enviada.");
        }
        Instant fin = ((Timestamp) sesion.get("fecha_expiracion")).toInstant();
        if (fin.isBefore(clock.instant())) {
            jdbc.update("UPDATE sesiones_evaluacion SET estado = 'expirada' WHERE id = ?", sesion.get("id"));
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_EXPIRED", "La sesión expiró.");
        }
        UUID varianteId = (UUID) sesion.get("variante_id");
        String scope = jwt.getClaimAsString("scope");
        UUID recursoId = (UUID) sesion.get("leccion_id") != null ? (UUID) sesion.get("leccion_id")
                : (UUID) sesion.get("nivel_id");
        if (!scope.equals(jwt.getClaimAsString("scope"))
                || !varianteId.toString().equals(jwt.getClaimAsString("variantId"))
                || !recursoId.toString().equals(jwt.getClaimAsString("resourceId"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }

        Map<String, Object> variante = jdbc.queryForMap("""
                SELECT contenido::text AS contenido, claves_respuesta::text AS claves
                FROM variantes_actividad WHERE id = ?
                """, varianteId);
        JsonNode publico = leer((String) variante.get("contenido"), JsonNode.class);
        String tipo = publico.path("type").asText("QUIZ");
        int total = switch (tipo) {
            case "WORD_SEARCH" -> publico.path("targetWords").size();
            case "HANGMAN" -> publico.path("puzzles").size();
            default -> publico.path("questions").size();
        };
        if (total == 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_ACTIVITY_RESPONSE",
                    "La actividad preparada no tiene ítems.");
        }
        int minimo = CHALLENGE.equals(scope) ? 6 : 4;
        int aciertos = corregir(publico, leer((String) variante.get("claves"), JsonNode.class), respuestas, total);
        boolean aprobado = aciertos >= minimo;

        int energiaGastada = 0;
        if (!aprobado) {
            energiaGastada = descontarEnergia(usuarioId);
        }
        Instant ahora = clock.instant();
        UUID intentoId = UUID.randomUUID();
        jdbc.update("""
                UPDATE sesiones_evaluacion SET estado = 'consumida', fecha_consumo = ? WHERE id = ?
                """, OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)), sesion.get("id"));
        jdbc.update("""
                INSERT INTO intentos_evaluacion (id, sesion_evaluacion_id, usuario_id, variante_id,
                    leccion_id, nivel_id, numero_intento, estado, aciertos, total_items, aprobado,
                    energia_descontada, respuestas_usuario, fecha_inicio, fecha_cierre, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?)
                """, intentoId, sesion.get("id"), usuarioId, varianteId,
                sesion.get("leccion_id"), sesion.get("nivel_id"),
                ((Number) jdbc.queryForObject("SELECT count(*) FROM intentos_evaluacion WHERE usuario_id = ?",
                        Long.class, usuarioId)).intValue() + 1,
                "cerrado", aciertos, total, aprobado, energiaGastada, escribir(respuestas),
                sesion.get("fecha_inicio"), OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)), clave);

        boolean primera = false;
        boolean siguienteLeccion = false;
        boolean siguienteNivel = false;
        int xp = 0;
        if (aprobado) {
            primera = CHALLENGE.equals(scope)
                    ? progresoNivel(usuarioId, recursoId, aciertos, ahora)
                    : progresoLeccion(usuarioId, recursoId, varianteId, aciertos, ahora);
            if (primera) {
                String origen = (CHALLENGE.equals(scope) ? "level:" : "lesson:") + recursoId;
                xp = jdbc.update("""
                        INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad,
                            fecha_otorgamiento, referencia_intento_id)
                        VALUES (?, ?, ?, ?, ?, now(), ?) ON CONFLICT DO NOTHING
                        """, UUID.randomUUID(), usuarioId, CHALLENGE.equals(scope) ? "desafio_nivel" : "leccion",
                        origen, CHALLENGE.equals(scope) ? 200 : 100, intentoId);
                if (xp > 0) {
                    xp = CHALLENGE.equals(scope) ? 200 : 100;
                }
            }
            if (CHALLENGE.equals(scope)) {
                siguienteNivel = desbloquearNivelSiguiente(usuarioId, recursoId);
            } else {
                siguienteLeccion = desbloquearLeccionSiguiente(usuarioId, recursoId);
            }
        }

        AssessmentResult resultado = new AssessmentResult(intentoId, new ActivityScope(scope, recursoId),
                aprobado, aciertos, total, minimo, energiaGastada, xp, List.of(),
                siguienteLeccion, siguienteNivel, energiaStatus(usuarioId), ahora);
        idem.guardar(usuarioId, "evaluar", clave, carga, 200, escribir(resultado));
        return resultado;
    }

    /**
     * Revelado del ahorcado dentro de una evaluación. Es de solo lectura: recalcula la máscara y los
     * errores a partir de la clave de la variante, sin guardar estado ni consumir la sesión. La nota
     * definitiva sigue decidiéndose en {@link #enviar}.
     */
    @Transactional(readOnly = true)
    public HangmanReveal revelar(UUID usuarioId, String token, String itemId, List<String> letras) {
        if (token == null || itemId == null || itemId.isBlank() || letras == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Solicitud de revelado inválida.");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        if (!usuarioId.toString().equals(jwt.getSubject()) || jwt.getId() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        List<Map<String, Object>> sesiones = jdbc.queryForList("""
                SELECT * FROM sesiones_evaluacion WHERE token_jti = ?
                """, UUID.fromString(jwt.getId()));
        if (sesiones.isEmpty() || !usuarioId.equals(sesiones.get(0).get("usuario_id"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        Map<String, Object> sesion = sesiones.get(0);
        if (!"preparada".equals(sesion.get("estado"))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ALREADY_CONSUMED", "La sesión ya fue enviada.");
        }
        Instant fin = ((Timestamp) sesion.get("fecha_expiracion")).toInstant();
        if (fin.isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_EXPIRED", "La sesión expiró.");
        }
        UUID varianteId = (UUID) sesion.get("variante_id");
        String scope = jwt.getClaimAsString("scope");
        UUID recursoId = sesion.get("leccion_id") != null ? (UUID) sesion.get("leccion_id")
                : (UUID) sesion.get("nivel_id");
        if (scope == null || !scope.equals(jwt.getClaimAsString("scope"))
                || !varianteId.toString().equals(jwt.getClaimAsString("variantId"))
                || !recursoId.toString().equals(jwt.getClaimAsString("resourceId"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Token de evaluación inválido.");
        }
        Map<String, Object> variante = jdbc.queryForMap("""
                SELECT contenido::text AS contenido, claves_respuesta::text AS claves
                FROM variantes_actividad WHERE id = ?
                """, varianteId);
        JsonNode publico = leer((String) variante.get("contenido"), JsonNode.class);
        if (!"HANGMAN".equals(publico.path("type").asText())) {
            throw invalida();
        }
        return revelarAhorcado(publico, leer((String) variante.get("claves"), JsonNode.class), itemId, letras);
    }

    public AttemptList intentos(UUID usuarioId, int limite) {
        List<AttemptSummary> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT i.id, i.leccion_id, i.nivel_id, i.aprobado, i.aciertos, i.total_items,
                       i.fecha_inicio, i.energia_descontada,
                       COALESCE((SELECT SUM(cantidad) FROM eventos_xp x
                                 WHERE x.referencia_intento_id = i.id), 0) AS xp
                FROM intentos_evaluacion i WHERE i.usuario_id = ?
                ORDER BY i.fecha_inicio DESC LIMIT ?
                """, usuarioId, limite)) {
            boolean leccion = fila.get("leccion_id") != null;
            items.add(new AttemptSummary((UUID) fila.get("id"),
                    new ActivityScope(leccion ? LESSON : CHALLENGE,
                            (UUID) (leccion ? fila.get("leccion_id") : fila.get("nivel_id"))),
                    (Boolean) fila.get("aprobado"), ((Number) fila.get("aciertos")).intValue(),
                    ((Number) fila.get("total_items")).intValue(),
                    ((Timestamp) fila.get("fecha_inicio")).toInstant(),
                    ((Number) fila.get("energia_descontada")).intValue(),
                    ((Number) fila.get("xp")).intValue()));
        }
        return new AttemptList(items, null);
    }

    public AttemptSummary intento(UUID usuarioId, UUID intentoId) {
        List<AttemptSummary> hallazgos = intentos(usuarioId, 1000).items().stream()
                .filter(i -> i.id().equals(intentoId)).toList();
        if (hallazgos.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Intento no encontrado.");
        }
        return hallazgos.get(0);
    }

    private int corregir(JsonNode publico, JsonNode claves, List<JsonNode> respuestas, int total) {
        return switch (publico.path("type").asText("QUIZ")) {
            case "WORD_SEARCH" -> corregirSopa(publico, respuestas, total);
            case "HANGMAN" -> corregirAhorcado(publico, claves, respuestas, total);
            default -> corregirQuiz(publico, claves, respuestas, total);
        };
    }

    private int corregirQuiz(JsonNode publico, JsonNode claves, List<JsonNode> respuestas, int total) {
        JsonNode preguntas = publico.path("questions");
        Map<String, Integer> indice = new HashMap<>();
        for (int i = 0; i < preguntas.size(); i++) {
            indice.put(preguntas.get(i).path("id").asText(), i);
        }
        if (respuestas.size() != total || (preguntas.size() > 0 && indice.size() != total)) {
            throw invalida();
        }
        List<String> esperadas = new ArrayList<>();
        JsonNode respuestaClave = claves.path("answers");
        for (int i = 0; i < preguntas.size(); i++) {
            String id = "";
            if (respuestaClave.isArray() && respuestaClave.size() > i) {
                JsonNode valor = respuestaClave.get(i);
                id = valor.isNumber()
                        ? preguntas.get(i).path("options").get(valor.asInt()).path("id").asText()
                        : valor.asText();
            }
            esperadas.add(id);
        }
        int aciertos = 0;
        Set<String> vistos = new HashSet<>();
        for (JsonNode respuesta : respuestas) {
            String itemId = respuesta.path("itemId").asText();
            Integer idx = indice.get(itemId);
            if (idx == null || !vistos.add(itemId)) throw invalida();
            if (idx < esperadas.size() && esperadas.get(idx).equals(respuesta.path("optionId").asText())) {
                aciertos++;
            }
        }
        return aciertos;
    }

    private int corregirSopa(JsonNode publico, List<JsonNode> respuestas, int total) {
        JsonNode palabras = publico.path("targetWords");
        JsonNode celdas = publico.path("cells");
        if (!palabras.isArray() || palabras.size() != total || respuestas.size() != total || !celdas.isArray()) {
            throw invalida();
        }
        Map<String, String> objetivo = new HashMap<>();
        for (JsonNode palabra : palabras) {
            objetivo.put(palabra.path("id").asText(), palabra.path("word").asText());
        }
        Set<String> vistos = new HashSet<>();
        int aciertos = 0;
        for (JsonNode respuesta : respuestas) {
            String id = respuesta.path("itemId").asText();
            String esperada = objetivo.get(id);
            if (esperada == null || !vistos.add(id)) throw invalida();
            int fila = respuesta.path("startRow").asInt(-1);
            int col = respuesta.path("startCol").asInt(-1);
            int filaFin = respuesta.path("endRow").asInt(-1);
            int colFin = respuesta.path("endCol").asInt(-1);
            if (fila < 0 || col < 0 || filaFin < 0 || colFin < 0
                    || fila >= celdas.size() || filaFin >= celdas.size()) throw invalida();
            JsonNode inicio = celdas.get(fila), fin = celdas.get(filaFin);
            if (!inicio.isArray() || !fin.isArray()
                    || col >= inicio.size() || colFin >= fin.size()) throw invalida();
            int df = filaFin - fila, dc = colFin - col;
            if (df != 0 && dc != 0 && Math.abs(df) != Math.abs(dc)) throw invalida();
            int largo = Math.max(Math.abs(df), Math.abs(dc)) + 1;
            StringBuilder seleccion = new StringBuilder();
            for (int i = 0; i < largo; i++) {
                int f = fila + i * Integer.signum(df), c = col + i * Integer.signum(dc);
                if (f < 0 || f >= celdas.size() || !celdas.get(f).isArray()
                        || c < 0 || c >= celdas.get(f).size()) throw invalida();
                seleccion.append(celdas.get(f).get(c).asText());
            }
            String texto = seleccion.toString();
            if (esperada.equals(texto) || esperada.equals(seleccion.reverse().toString())) aciertos++;
        }
        return aciertos;
    }

    /** Recalcula máscara y errores de un puzzle con la misma lógica que la corrección final. */
    private HangmanReveal revelarAhorcado(JsonNode publico, JsonNode claves, String itemId, List<String> letras) {
        JsonNode puzzles = publico.path("puzzles");
        JsonNode palabras = claves.path("words");
        if (!puzzles.isArray() || !palabras.isArray() || puzzles.size() != palabras.size()) throw invalida();
        int idx = -1;
        for (int i = 0; i < puzzles.size(); i++) {
            if (itemId.equals(puzzles.get(i).path("id").asText())) { idx = i; break; }
        }
        if (idx < 0) throw invalida();
        JsonNode termino = palabras.get(idx);
        String palabra = termino.path("word").asText(termino.path("term").asText(""))
                .toUpperCase(java.util.Locale.ROOT);
        if (palabra.isEmpty()) throw invalida();
        int maxErrores = puzzles.get(idx).path("maxMistakes").asInt(0);
        if (maxErrores <= 0) throw invalida();
        Set<String> necesarias = new HashSet<>();
        for (char letra : palabra.toCharArray()) necesarias.add(String.valueOf(letra));
        Set<String> adivinadas = new HashSet<>();
        int errores = 0;
        boolean terminado = false;
        for (String letra : letras) {
            String valor = letra == null ? "" : letra.trim().toUpperCase(java.util.Locale.ROOT);
            if (!valor.matches("[A-ZÑ]") || !adivinadas.add(valor)) throw invalida();
            if (!necesarias.contains(valor) && ++errores >= maxErrores) { terminado = true; break; }
            if (adivinadas.containsAll(necesarias)) { terminado = true; break; }
        }
        StringBuilder mascara = new StringBuilder();
        for (char letra : palabra.toCharArray()) {
            mascara.append(adivinadas.contains(String.valueOf(letra)) ? letra : '_');
        }
        int restantes = Math.max(maxErrores - errores, 0);
        boolean ganado = terminado && restantes > 0 && adivinadas.containsAll(necesarias);
        return new HangmanReveal(itemId, mascara.toString(), restantes, terminado, ganado);
    }

    private int corregirAhorcado(JsonNode publico, JsonNode claves, List<JsonNode> respuestas, int total) {
        JsonNode puzzles = publico.path("puzzles");
        JsonNode palabras = claves.path("words");
        if (!puzzles.isArray() || puzzles.size() != total || !palabras.isArray() || palabras.size() != total
                || respuestas.size() != total) throw invalida();
        Map<String, Integer> indice = new HashMap<>();
        for (int i = 0; i < puzzles.size(); i++) {
            indice.put(puzzles.get(i).path("id").asText(), i);
        }
        Set<String> vistos = new HashSet<>();
        int aciertos = 0;
        for (JsonNode respuesta : respuestas) {
            String itemId = respuesta.path("itemId").asText();
            Integer idx = indice.get(itemId);
            if (idx == null || !vistos.add(itemId)) throw invalida();
            JsonNode letras = respuesta.path("guessedLetters");
            if (!letras.isArray()) throw invalida();
            JsonNode termino = palabras.get(idx);
            String palabra = termino.path("word").asText(termino.path("term").asText(""))
                    .toUpperCase(java.util.Locale.ROOT);
            if (palabra.isEmpty()) throw invalida();
            Set<String> necesarias = new HashSet<>();
            for (char letra : palabra.toCharArray()) necesarias.add(String.valueOf(letra));
            Set<String> adivinadas = new HashSet<>();
            int errores = 0;
            int maxErrores = puzzles.get(idx).path("maxMistakes").asInt(0);
            if (maxErrores <= 0) throw invalida();
            for (JsonNode letra : letras) {
                String valor = letra.asText("").trim().toUpperCase(java.util.Locale.ROOT);
                if (!valor.matches("[A-ZÑ]") || !adivinadas.add(valor)) throw invalida();
                if (!necesarias.contains(valor) && ++errores >= maxErrores) break;
                if (adivinadas.containsAll(necesarias)) break;
            }
            if (errores < maxErrores && adivinadas.containsAll(necesarias)) aciertos++;
        }
        return aciertos;
    }

    private ApiException invalida() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_ACTIVITY_RESPONSE",
                "Las respuestas no corresponden a la actividad.");
    }

    private boolean progresoLeccion(UUID usuarioId, UUID leccionId, UUID varianteId, int aciertos, Instant ahora) {
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT id, fecha_primera_aprobacion FROM progreso_leccion WHERE usuario_id = ? AND leccion_id = ?",
                usuarioId, leccionId);
        OffsetDateTime fecha = OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC));
        if (filas.isEmpty()) {
            jdbc.update("""
                    INSERT INTO progreso_leccion (id, usuario_id, leccion_id, version_aprobada_id, estado,
                        fecha_primera_aprobacion, fecha_ultimo_intento, intentos_totales, mejor_puntaje)
                    VALUES (?, ?, ?, (SELECT version_leccion_id FROM variantes_fuentes WHERE variante_id = ? LIMIT 1),
                        'aprobada', ?, ?, 1, ?)
                    """, UUID.randomUUID(), usuarioId, leccionId, varianteId, fecha, fecha, aciertos);
            return true;
        }
        jdbc.update("""
                UPDATE progreso_leccion SET estado = 'aprobada',
                    fecha_primera_aprobacion = COALESCE(fecha_primera_aprobacion, ?),
                    fecha_ultimo_intento = ?, intentos_totales = intentos_totales + 1,
                    mejor_puntaje = GREATEST(mejor_puntaje, ?) WHERE id = ?
                """, fecha, fecha, aciertos, filas.get(0).get("id"));
        return filas.get(0).get("fecha_primera_aprobacion") == null;
    }

    private boolean progresoNivel(UUID usuarioId, UUID nivelId, int aciertos, Instant ahora) {
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT id, fecha_aprobacion FROM progreso_nivel WHERE usuario_id = ? AND nivel_id = ?",
                usuarioId, nivelId);
        OffsetDateTime fecha = OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC));
        if (filas.isEmpty()) {
            jdbc.update("""
                    INSERT INTO progreso_nivel (id, usuario_id, nivel_id, estado, fecha_aprobacion,
                        fecha_desbloqueo, mejor_puntaje, intentos_totales)
                    VALUES (?, ?, ?, 'aprobado', ?, ?, ?, 1)
                    """, UUID.randomUUID(), usuarioId, nivelId, fecha, fecha, aciertos);
            return true;
        }
        jdbc.update("""
                UPDATE progreso_nivel SET estado = 'aprobado', fecha_aprobacion = COALESCE(fecha_aprobacion, ?),
                    mejor_puntaje = GREATEST(mejor_puntaje, ?), intentos_totales = intentos_totales + 1
                WHERE id = ?
                """, fecha, aciertos, filas.get(0).get("id"));
        return filas.get(0).get("fecha_aprobacion") == null;
    }

    private boolean desbloquearLeccionSiguiente(UUID usuarioId, UUID leccionId) {
        Map<String, Object> actual = jdbc.queryForMap("SELECT nivel_id, posicion FROM lecciones WHERE id = ?", leccionId);
        List<UUID> siguiente = jdbc.queryForList("""
                SELECT id FROM lecciones WHERE nivel_id = ? AND posicion = ?
                """, UUID.class, actual.get("nivel_id"), ((Number) actual.get("posicion")).intValue() + 1);
        if (siguiente.isEmpty()) {
            return false;
        }
        jdbc.update("""
                INSERT INTO progreso_leccion (id, usuario_id, leccion_id, estado)
                VALUES (?, ?, ?, 'disponible') ON CONFLICT (usuario_id, leccion_id) DO NOTHING
                """, UUID.randomUUID(), usuarioId, siguiente.get(0));
        return true;
    }

    private boolean desbloquearNivelSiguiente(UUID usuarioId, UUID nivelId) {
        List<UUID> siguiente = jdbc.queryForList("""
                SELECT id FROM niveles WHERE orden = (SELECT orden + 1 FROM niveles WHERE id = ?)
                """, UUID.class, nivelId);
        if (siguiente.isEmpty()) {
            return false;
        }
        jdbc.update("""
                INSERT INTO progreso_nivel (id, usuario_id, nivel_id, estado, fecha_desbloqueo)
                VALUES (?, ?, ?, 'disponible', now())
                ON CONFLICT (usuario_id, nivel_id) DO NOTHING
                """, UUID.randomUUID(), usuarioId, siguiente.get(0));
        return true;
    }

    private int descontarEnergia(UUID usuarioId) {
        jdbc.update("INSERT INTO estado_energia (usuario_id) VALUES (?) ON CONFLICT DO NOTHING", usuarioId);
        recargarEnergia(usuarioId);
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT energia_actual, version_optimista FROM estado_energia WHERE usuario_id = ?", usuarioId);
        if (filas.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ENERGY", "Sin energía.");
        }
        OffsetDateTime ahora = OffsetDateTime.from(clock.instant().atOffset(ZoneOffset.UTC));
        int actualizadas = jdbc.update("""
                UPDATE estado_energia SET energia_actual = energia_actual - 1,
                    version_optimista = version_optimista + 1, fecha_ultima_actualizacion = ?,
                    proxima_recarga_en = CASE WHEN energia_actual = 4 THEN ? ELSE proxima_recarga_en END
                WHERE usuario_id = ? AND energia_actual > 0 AND version_optimista = ?
                """, ahora, ahora.plus(java.time.Duration.ofHours(6)), usuarioId,
                filas.get(0).get("version_optimista"));
        if (actualizadas == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ENERGY", "Sin energía.");
        }
        return 1;
    }

    private void recargarEnergia(UUID usuarioId) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement ps = connection.prepareStatement("SELECT recargar_energia(?)")) {
                ps.setObject(1, usuarioId);
                ps.executeQuery().close();
            }
            return null;
        });
    }

    private int energiaActual(UUID usuarioId) {
        List<Integer> valores = jdbc.queryForList(
                "SELECT energia_actual FROM estado_energia WHERE usuario_id = ?", Integer.class, usuarioId);
        return valores.isEmpty() ? 4 : valores.get(0);
    }

    private EnergyStatus energiaStatus(UUID usuarioId) {
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT energia_actual, proxima_recarga_en FROM estado_energia WHERE usuario_id = ?", usuarioId);
        int actual = filas.isEmpty() ? 4 : ((Number) filas.get(0).get("energia_actual")).intValue();
        Instant proxima = filas.isEmpty() || filas.get(0).get("proxima_recarga_en") == null ? null
                : ((Timestamp) filas.get(0).get("proxima_recarga_en")).toInstant();
        return new EnergyStatus(actual, 4, proxima, 21600, clock.instant());
    }

    private GameType juego(String tipo) {
        String valor = tipo == null ? "" : tipo.toUpperCase();
        if (valor.contains("SOPA")) {
            return GameType.SOPA;
        }
        if (valor.contains("AHORCADO")) {
            return GameType.AHORCADO;
        }
        return GameType.QUIZ;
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
