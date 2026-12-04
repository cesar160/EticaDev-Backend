package com.eticadev.games;

import com.eticadev.activities.VariantService;
import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.common.ApiException;
import com.eticadev.common.IdempotencyStore;
import com.eticadev.games.dto.GameDtos.GameActionRequest;
import com.eticadev.games.dto.GameDtos.GameOptions;
import com.eticadev.games.dto.GameDtos.GameProgress;
import com.eticadev.games.dto.GameDtos.GameResult;
import com.eticadev.games.dto.GameDtos.GameSession;
import com.eticadev.games.dto.GameDtos.GameSessionList;
import com.eticadev.games.dto.GameDtos.GameStartRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

/** Repaso sin energía: estado persistido, acciones validadas y recompensa única por juego/ámbito. */
@Service
public class GameService {

    private static final int MINUTOS = 30;
    private static final int XP_PRIMERA_VICTORIA = 20;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;
    private final VariantService variants;
    private final IdempotencyStore idem;

    public GameService(JdbcTemplate jdbc, ObjectMapper json, Clock clock,
                       VariantService variants, IdempotencyStore idem) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
        this.variants = variants;
        this.idem = idem;
    }

    public GameOptions options(UUID usuarioId) {
        List<UUID> niveles = jdbc.queryForList("""
                SELECT DISTINCT l.nivel_id FROM progreso_leccion p JOIN lecciones l ON l.id = p.leccion_id
                WHERE p.usuario_id = ? AND p.fecha_primera_aprobacion IS NOT NULL ORDER BY l.nivel_id
                """, UUID.class, usuarioId);
        return new GameOptions(List.of("QUIZ", "WORD_SEARCH", "HANGMAN"), !niveles.isEmpty(),
                niveles, 0, XP_PRIMERA_VICTORIA);
    }

    @Transactional
    public GameSession start(UUID usuarioId, GameStartRequest request, String clave) {
        validar(request);
        String carga = "iniciar:" + request.gameType() + ":" + request.mode() + ":" + request.levelId();
        String previo = idem.resultadoPrevio(usuarioId, "iniciar_juego", clave, carga);
        if (previo != null) {
            return leer(previo, GameSession.class);
        }
        List<UUID> fuentes = versionesRepaso(usuarioId, request);
        if (fuentes.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTENT_LOCKED", "No hay lecciones completadas para este ámbito.");
        }
        GameType juego = juego(request.gameType());
        var variante = variants.obtener(ContextType.REPASO, juego, null, fuentes, items(juego));
        Instant ahora = clock.instant();
        JsonNode estado = estadoInicial(items(juego), juego);
        if (juego == GameType.AHORCADO) {
            prepararPalabra((ObjectNode) estado, leer(variante.publicContentJson(), JsonNode.class), 0);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sesiones_repaso (id, usuario_id, variante_id, tipo_juego, modo, nivel_id,
                    estado, fecha_creacion, fecha_expiracion, estado_juego)
                VALUES (?, ?, ?, ?, ?, ?, 'activa', ?, ?, CAST(? AS jsonb))
                """, id, usuarioId, variante.id(), dbJuego(juego),
                "LEVEL".equals(request.mode()) ? "por_nivel" : "general", request.levelId(),
                OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)),
                OffsetDateTime.from(ahora.plus(java.time.Duration.ofMinutes(MINUTOS)).atOffset(ZoneOffset.UTC)),
                escribir(estado));
        GameSession respuesta = new GameSession(id, request.gameType(), request.mode(), request.levelId(),
                "ACTIVE", actividadPublica(leer(variante.publicContentJson(), JsonNode.class), juego), progreso(estado), null,
                ahora, ahora.plus(java.time.Duration.ofMinutes(MINUTOS)));
        idem.guardar(usuarioId, "iniciar_juego", clave, carga, 201, escribir(respuesta));
        return respuesta;
    }

    @Transactional
    public GameSession session(UUID usuarioId, UUID sessionId) {
        Map<String, Object> fila = jdbc.queryForMap(
                "SELECT * FROM sesiones_repaso WHERE id = ? AND usuario_id = ?", sessionId, usuarioId);
        String estadoDb = (String) fila.get("estado");
        if ("activa".equals(estadoDb)
                && ((Timestamp) fila.get("fecha_expiracion")).toInstant().isBefore(clock.instant())) {
            jdbc.update("UPDATE sesiones_repaso SET estado = 'expirada' WHERE id = ?", sessionId);
            estadoDb = "expirada";
        }
        return mapear(fila, estadoDb);
    }

    @Transactional
    public GameSession action(UUID usuarioId, UUID sessionId, GameActionRequest request, String clave) {
        if (request == null || request.action() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Falta la acción.");
        }
        JsonNode accion = request.action();
        String carga = "accion:" + sessionId + ":" + escribir(accion);
        String previo = idem.resultadoPrevio(usuarioId, "accion_juego", clave, carga);
        if (previo != null) {
            return leer(previo, GameSession.class);
        }
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT * FROM sesiones_repaso WHERE id = ? AND usuario_id = ? FOR UPDATE", sessionId, usuarioId);
        if (filas.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Partida no encontrada.");
        }
        Map<String, Object> fila = filas.get(0);
        if (!"activa".equals(fila.get("estado"))) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ALREADY_CONSUMED", "La partida ya terminó.");
        }
        if (((Timestamp) fila.get("fecha_expiracion")).toInstant().isBefore(clock.instant())) {
            jdbc.update("UPDATE sesiones_repaso SET estado = 'expirada' WHERE id = ?", sessionId);
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_EXPIRED", "La partida expiró.");
        }

        JsonNode estado = leer(textoJson(fila.get("estado_juego")), JsonNode.class);
        String juegoDb = (String) fila.get("tipo_juego");
        GameType juego = desdeDb(juegoDb);
        String tipoAccion = accion.path("type").asText();
        Map<String, Object> variante = jdbc.queryForMap("""
                SELECT contenido::text AS contenido, claves_respuesta::text AS claves
                FROM variantes_actividad WHERE id = ?
                """, fila.get("variante_id"));
        JsonNode publico = leer((String) variante.get("contenido"), JsonNode.class);
        JsonNode claves = leer((String) variante.get("claves"), JsonNode.class);
        aplicarAccion(juego, tipoAccion, accion, estado, publico, claves);

        boolean terminado = estado.path("finished").asBoolean()
                || estado.path("completedItems").asInt() >= estado.path("totalItems").asInt();
        int correctos = estado.path("correctas").asInt(0);
        boolean exito = terminado && correctos >= minimo(juego);
        String estadoFinal = !terminado ? "activa" : exito ? "completada" : "fallida";
        GameResult resultado = null;
        Instant ahora = clock.instant();
        if (terminado) {
            resultado = new GameResult(exito, correctos, estado.path("totalItems").asInt(),
                    exito ? otorgarXp(usuarioId, juego, fila, ahora) : 0, 0, ahora);
            ((ObjectNode) estado).put("resultadoJson", escribir(resultado));
            jdbc.update("""
                    UPDATE sesiones_repaso SET estado = ?, fecha_completado = ?,
                        resultado = CAST(? AS jsonb), estado_juego = CAST(? AS jsonb),
                        recompensa_otorgada = ? WHERE id = ?
                    """, estadoFinal, OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)),
                    escribir(resultado), escribir(estado), resultado.xpAwarded() > 0, sessionId);
        } else {
            jdbc.update("UPDATE sesiones_repaso SET estado_juego = CAST(? AS jsonb) WHERE id = ?",
                    escribir(estado), sessionId);
        }
        Map<String, Object> actualizado = new HashMap<>(fila);
        actualizado.put("estado", estadoFinal);
        actualizado.put("estado_juego", escribir(estado));
        actualizado.put("resultado", resultado == null ? null : escribir(resultado));
        GameSession respuesta = mapear(actualizado, estadoFinal);
        idem.guardar(usuarioId, "accion_juego", clave, carga, 200, escribir(respuesta));
        return respuesta;
    }

    @Transactional
    public void abandon(UUID usuarioId, UUID sessionId) {
        Map<String, Object> fila = jdbc.queryForMap(
                "SELECT estado FROM sesiones_repaso WHERE id = ? AND usuario_id = ?", sessionId, usuarioId);
        if ("activa".equals(fila.get("estado"))) {
            jdbc.update("UPDATE sesiones_repaso SET estado = 'abandonada' WHERE id = ?", sessionId);
        }
    }

    public GameSessionList sessions(UUID usuarioId, int limite) {
        List<GameSession> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT * FROM sesiones_repaso WHERE usuario_id = ?
                ORDER BY fecha_creacion DESC LIMIT ?
                """, usuarioId, limite)) {
            items.add(mapear(fila, (String) fila.get("estado")));
        }
        return new GameSessionList(items);
    }

    private void validar(GameStartRequest request) {
        if (request.gameType() == null || request.mode() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Faltan datos del juego.");
        }
        boolean nivel = "LEVEL".equals(request.mode());
        boolean general = "GENERAL".equals(request.mode());
        if (!nivel && !general) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Modo inválido.");
        }
        if (nivel && request.levelId() == null || !nivel && request.levelId() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "levelId inconsistente con el modo.");
        }
    }

    private List<UUID> versionesRepaso(UUID usuarioId, GameStartRequest request) {
        String sql = """
                SELECT COALESCE(p.version_aprobada_id, l.version_vigente_id) AS version_id
                FROM progreso_leccion p JOIN lecciones l ON l.id = p.leccion_id
                WHERE p.usuario_id = ? AND p.fecha_primera_aprobacion IS NOT NULL
                """;
        if ("LEVEL".equals(request.mode())) {
            sql += " AND l.nivel_id = ?";
            return jdbc.queryForList(sql, UUID.class, usuarioId, request.levelId());
        }
        return jdbc.queryForList(sql, UUID.class, usuarioId);
    }

    private void aplicarAccion(GameType juego, String tipo, JsonNode accion, JsonNode estado,
                               JsonNode publico, JsonNode claves) {
        ObjectNode mutable = (ObjectNode) estado;
        switch (juego) {
            case QUIZ -> {
                if (!"QUIZ_CHOICE".equals(tipo)) {
                    throw invalida();
                }
                String itemId = accion.path("itemId").asText();
                Map<String, String> respuestas = new HashMap<>();
                estado.path("quizAnswers").fields().forEachRemaining(e ->
                        respuestas.put(e.getKey(), e.getValue().asText()));
                if (respuestas.containsKey(itemId)) {
                    return; // reintento de la misma respuesta: idempotente
                }
                int idx = indiceItem(publico.path("questions"), itemId);
                if (idx < 0) {
                    throw invalida();
                }
                if (indiceItem(publico.path("questions").get(idx).path("options"), accion.path("optionId").asText()) < 0) {
                    throw invalida();
                }
                JsonNode respuestaClave = claves.path("answers");
                String esperado = "";
                if (respuestaClave.isArray() && respuestaClave.size() > idx) {
                    JsonNode v = respuestaClave.get(idx);
                    esperado = v.isNumber()
                            ? publico.path("questions").get(idx).path("options").get(v.asInt()).path("id").asText()
                            : v.asText();
                }
                respuestas.put(itemId, accion.path("optionId").asText());
                ObjectNode respuestasNode = json.createObjectNode();
                respuestas.forEach(respuestasNode::put);
                mutable.set("quizAnswers", respuestasNode);
                mutable.put("completedItems", respuestas.size());
                if (esperado.equals(accion.path("optionId").asText())) {
                    mutable.put("correctas", mutable.path("correctas").asInt(0) + 1);
                }
            }
            case SOPA -> {
                if ("FINISH_WORD_SEARCH".equals(tipo)) {
                    mutable.put("finished", true);
                    break;
                }
                if (!"WORD_FOUND".equals(tipo)) {
                    throw invalida();
                }
                Set<String> encontradas = new HashSet<>();
                estado.path("foundWordIds").forEach(n -> encontradas.add(n.asText()));
                String wordId = accion.path("wordId").asText();
                boolean valida = false;
                for (JsonNode palabra : publico.path("targetWords")) {
                    if (palabra.path("id").asText().equals(wordId)) {
                        valida = true;
                    }
                }
                if (!valida) {
                    throw invalida();
                }
                validarSeleccion(publico, accion, wordId);
                encontradas.add(wordId);
                ObjectNode selecciones = mutable.with("foundSelections");
                if (!selecciones.has(wordId)) {
                    ObjectNode puntos = selecciones.putObject(wordId);
                    puntos.set("start", accion.path("start"));
                    puntos.set("end", accion.path("end"));
                }
                var array = mutable.putArray("foundWordIds");
                encontradas.forEach(array::add);
                mutable.put("completedItems", encontradas.size());
                mutable.put("correctas", encontradas.size());
            }
            case AHORCADO -> {
                int actual = estado.path("completedItems").asInt();
                JsonNode puzzle = publico.path("puzzles").path(actual);
                if (!puzzle.path("id").asText().equals(accion.path("puzzleId").asText())) {
                    throw invalida();
                }
                if ("NEXT_WORD".equals(tipo)) {
                    if (!estado.path("wordFinished").asBoolean()) throw invalida();
                    mutable.put("completedItems", actual + 1);
                    if (actual + 1 < estado.path("totalItems").asInt()) prepararPalabra(mutable, publico, actual + 1);
                    break;
                }
                if (!"LETTER_GUESS".equals(tipo) || estado.path("wordFinished").asBoolean()) throw invalida();
                String letra = accion.path("letter").asText().toUpperCase(java.util.Locale.ROOT);
                if (!letra.matches("[A-ZÑ]")) throw invalida();
                Set<String> letras = new HashSet<>();
                estado.path("guessedLetters").forEach(n -> letras.add(n.asText()));
                if (!letras.add(letra)) return;
                ArrayNodeMock.setLetras(mutable, letras);
                JsonNode termino = claves.path("words").path(actual);
                String palabra = termino.path("word").asText(termino.path("term").asText()).toUpperCase(java.util.Locale.ROOT);
                if (!palabra.contains(letra)) {
                    mutable.put("mistakesRemaining", Math.max(0, mutable.path("mistakesRemaining").asInt() - 1));
                }
                StringBuilder mascara = new StringBuilder();
                for (char c : palabra.toCharArray()) mascara.append(letras.contains(String.valueOf(c)) ? c : '_');
                mutable.put("revealedMask", mascara.toString());
                boolean resuelta = mascara.indexOf("_") < 0;
                mutable.put("wordFinished", resuelta || mutable.path("mistakesRemaining").asInt() == 0);
                if (resuelta) mutable.put("correctas", mutable.path("correctas").asInt() + 1);
            }
        }
    }

    private JsonNode actividadPublica(JsonNode contenido, GameType juego) {
        ObjectNode copia = contenido.deepCopy();
        if (juego == GameType.AHORCADO) copia.remove("terms");
        copia.put("minCorrect", minimo(juego));
        return copia;
    }

    private void prepararPalabra(ObjectNode estado, JsonNode publico, int indice) {
        JsonNode puzzle = publico.path("puzzles").path(indice);
        estado.put("currentItemId", puzzle.path("id").asText());
        estado.put("revealedMask", "_".repeat(puzzle.path("wordLength").asInt()));
        estado.put("mistakesRemaining", puzzle.path("maxMistakes").asInt(6));
        estado.put("wordFinished", false);
        estado.putArray("guessedLetters");
    }

    private void validarSeleccion(JsonNode publico, JsonNode accion, String wordId) {
        JsonNode inicio = accion.path("start"), fin = accion.path("end");
        for (JsonNode punto : List.of(inicio, fin)) {
            if (!punto.path("row").isIntegralNumber() || !punto.path("col").isIntegralNumber()) throw invalida();
        }
        int r = inicio.path("row").asInt(), c = inicio.path("col").asInt();
        int er = fin.path("row").asInt(), ec = fin.path("col").asInt();
        JsonNode filas = publico.path("cells");
        if (r < 0 || er < 0 || r >= filas.size() || er >= filas.size()
                || c < 0 || ec < 0 || c >= filas.path(r).size() || ec >= filas.path(er).size()) throw invalida();
        int dr = er - r, dc = ec - c;
        if (dr != 0 && dc != 0 && Math.abs(dr) != Math.abs(dc)) throw invalida();
        int largo = Math.max(Math.abs(dr), Math.abs(dc)) + 1;
        StringBuilder seleccion = new StringBuilder();
        for (int i = 0; i < largo; i++) {
            seleccion.append(filas.path(r + i * Integer.signum(dr)).path(c + i * Integer.signum(dc)).asText());
        }
        JsonNode objetivo = publico.path("targetWords").get(indiceItem(publico.path("targetWords"), wordId));
        String palabra = objetivo.path("word").asText();
        if (!palabra.equals(seleccion.toString()) && !palabra.equals(seleccion.reverse().toString())) throw invalida();
    }

    private int otorgarXp(UUID usuarioId, GameType juego, Map<String, Object> sesion, Instant ahora) {
        String ambito = "por_nivel".equals(sesion.get("modo"))
                ? "LEVEL:" + sesion.get("nivel_id") : "GENERAL";
        String clave = "review:" + dbJuego(juego) + ":" + ambito;
        int insertadas = jdbc.update("""
                INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad,
                    fecha_otorgamiento, referencia_sesion_id)
                VALUES (?, ?, 'repaso', ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, UUID.randomUUID(), usuarioId, clave, XP_PRIMERA_VICTORIA,
                OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC)), sesion.get("id"));
        return insertadas > 0 ? XP_PRIMERA_VICTORIA : 0;
    }

    private JsonNode estadoInicial(int total, GameType juego) {
        ObjectNode estado = json.createObjectNode();
        estado.put("completedItems", 0);
        estado.put("totalItems", total);
        estado.put("correctas", 0);
        if (juego == GameType.AHORCADO) {
            estado.put("mistakesRemaining", 5);
        }
        estado.set("guessedLetters", json.createArrayNode());
        estado.set("foundWordIds", json.createArrayNode());
        estado.put("resultado", "activa");
        estado.set("quizAnswers", json.createObjectNode());
        return estado;
    }

    private GameProgress progreso(JsonNode estado) {
        List<String> letras = new ArrayList<>();
        estado.path("guessedLetters").forEach(n -> letras.add(n.asText()));
        List<String> encontradas = new ArrayList<>();
        estado.path("foundWordIds").forEach(n -> encontradas.add(n.asText()));
        Map<String, String> respuestas = new HashMap<>();
        estado.path("quizAnswers").fields().forEachRemaining(e ->
                respuestas.put(e.getKey(), e.getValue().asText()));
        JsonNode errores = estado.get("mistakesRemaining");
        String resultado = estado.path("resultado").asText();
        boolean terminado = estado.path("completedItems").asInt() >= estado.path("totalItems").asInt();
        return new GameProgress(estado.path("completedItems").asInt(), estado.path("totalItems").asInt(),
                errores == null || errores.isNull() ? null : errores.asInt(),
                estado.has("currentItemId") ? estado.path("currentItemId").asText() : null, letras,
                estado.has("revealedMask") ? estado.path("revealedMask").asText() : null, encontradas, respuestas,
                estado.path("foundSelections"));
    }

    private GameSession mapear(Map<String, Object> fila, String estadoDb) {
        JsonNode estado = leer(textoJson(fila.get("estado_juego")), JsonNode.class);
        Object clave = fila.get("resultado");
        GameResult resultado = clave == null ? null : leer(clave.toString(), GameResult.class);
        Map<String, Object> variante = jdbc.queryForMap(
                "SELECT contenido::text AS contenido FROM variantes_actividad WHERE id = ?", fila.get("variante_id"));
        boolean nivel = "por_nivel".equals(fila.get("modo"));
        return new GameSession((UUID) fila.get("id"), apiJuego((String) fila.get("tipo_juego")),
                nivel ? "LEVEL" : "GENERAL", (UUID) fila.get("nivel_id"), estadoApi(estadoDb),
                actividadPublica(leer((String) variante.get("contenido"), JsonNode.class), desdeDb((String) fila.get("tipo_juego"))), progreso(estado), resultado,
                ((Timestamp) fila.get("fecha_creacion")).toInstant(),
                ((Timestamp) fila.get("fecha_expiracion")).toInstant());
    }

    private int indiceItem(JsonNode items, String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).path("id").asText().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private int items(GameType juego) {
        return switch (juego) {
            case QUIZ -> 5;
            case SOPA -> 6;
            case AHORCADO -> 5;
        };
    }

    private int minimo(GameType juego) {
        return juego == GameType.SOPA ? 6 : 4;
    }

    private GameType juego(String valor) {
        return switch (valor) {
            case "WORD_SEARCH" -> GameType.SOPA;
            case "HANGMAN" -> GameType.AHORCADO;
            case "QUIZ" -> GameType.QUIZ;
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Juego no soportado.");
        };
    }

    private GameType desdeDb(String valor) {
        return switch (valor) {
            case "sopa_letras" -> GameType.SOPA;
            case "ahorcado" -> GameType.AHORCADO;
            default -> GameType.QUIZ;
        };
    }

    private String dbJuego(GameType juego) {
        return switch (juego) {
            case QUIZ -> "quiz";
            case SOPA -> "sopa_letras";
            case AHORCADO -> "ahorcado";
        };
    }

    private String apiJuego(String valor) {
        return switch (valor) {
            case "sopa_letras" -> "WORD_SEARCH";
            case "ahorcado" -> "HANGMAN";
            default -> "QUIZ";
        };
    }

    private String estadoApi(String valor) {
        return switch (valor) {
            case "completada" -> "COMPLETED";
            case "fallida" -> "FAILED";
            case "expirada" -> "EXPIRED";
            case "abandonada" -> "ABANDONED";
            default -> "ACTIVE";
        };
    }

    private ApiException invalida() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_ACTIVITY_RESPONSE",
                "La acción no corresponde al juego.");
    }

    private String textoJson(Object valor) {
        return valor == null ? null : valor.toString();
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

    private static final class ArrayNodeMock {
        static void setLetras(ObjectNode estado, Set<String> letras) {
            var array = estado.putArray("guessedLetters");
            letras.forEach(array::add);
        }
    }
}
