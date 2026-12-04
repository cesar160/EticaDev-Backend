package com.eticadev.activities;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationDraft;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest;
import com.eticadev.activities.port.GenerationException;
import com.eticadev.common.ApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Reutiliza variantes validadas; si no existe, pide un borrador al puerto interno,
 * valida forma y significado, y persiste contenido publico y claves separadas.
 * Ninguna llamada aqui decide XP, energia ni desbloqueos.
 */
@Service
public class VariantService {

    private static final int SCHEMA_VERSION = 3;
    private static final String LOCALE = "es-MX";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ActivityGenerationPort generator;

    public VariantService(JdbcTemplate jdbc, ObjectMapper json, ActivityGenerationPort generator) {
        this.jdbc = jdbc;
        this.json = json;
        this.generator = generator;
    }

    public record Variant(UUID id, GameType gameType, String publicContentJson, String answerKeyJson,
                          List<UUID> sourceVersionIds) {
    }

    @Transactional
    public Variant obtener(ContextType contexto, GameType juego, UUID scopeId,
                           List<UUID> versionesFuente, int items) {
        List<UUID> fuentes = new ArrayList<>(new LinkedHashSet<>(versionesFuente));
        Variant reutilizable = buscarValida(contexto, juego, scopeId, fuentes, items);
        if (reutilizable != null) {
            return reutilizable;
        }

        GenerationRequest peticion = new GenerationRequest(contexto, juego, fuentes,
                contenidoAprobado(fuentes), items, LOCALE, SCHEMA_VERSION);
        GenerationDraft borrador;
        try {
            borrador = generator.generate(peticion);
        } catch (GenerationException ex) {
            throw noDisponible(ex);
        } catch (RuntimeException ex) {
            throw noDisponible(ex);
        }
        validar(borrador, peticion);
        if (juego == GameType.QUIZ) {
            borrador = distribuirRespuestas(borrador);
        }

        UUID id = UUID.randomUUID();
        String claves = borrador.answerKeyJson();
        if (contexto == ContextType.REPASO) {
            // Los triggers v6 no permiten variantes_fuentes en repaso: la trazabilidad de versiones
            // se guarda dentro de claves_respuesta (siempre privada del servidor).
            try {
                ObjectNode clavesNode = (ObjectNode) json.readTree(claves);
                ArrayNode fuentesNode = clavesNode.putArray("sourceVersionIds");
                fuentes.forEach(v -> fuentesNode.add(v.toString()));
                claves = clavesNode.toString();
            } catch (JsonProcessingException ex) {
                throw noDisponible(ex);
            }
        }
        jdbc.update("INSERT INTO variantes_actividad (id, contexto_tipo, leccion_id, nivel_id, tipo_juego, "
                        + "contenido, claves_respuesta, version_esquema, validada, fecha_validacion, "
                        + "validador_por, activa) VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), "
                        + "?, true, now(), 'spring-boot', true)",
                id, contexto(contexto), contexto == ContextType.LECCION ? scopeId : null,
                contexto == ContextType.DESAFIO_NIVEL ? scopeId : null,
                juego.name().equals("SOPA") ? "sopa_letras" : juego.name().toLowerCase(),
                borrador.publicContentJson(), claves, borrador.schemaVersion());
        if (contexto != ContextType.REPASO) {
            for (UUID version : fuentes) {
                jdbc.update("INSERT INTO variantes_fuentes (variante_id, version_leccion_id) VALUES (?, ?)",
                        id, version);
            }
        }
        return new Variant(id, juego, borrador.publicContentJson(), claves, fuentes);
    }

    private Variant buscarValida(ContextType contexto, GameType juego, UUID scopeId, List<UUID> fuentes, int items) {
        List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT id, contenido::text AS contenido, version_esquema FROM variantes_actividad
                WHERE validada AND activa AND contexto_tipo = ? AND tipo_juego = ?
                """, contexto(contexto), juego.name().equals("SOPA") ? "sopa_letras" : juego.name().toLowerCase());
        for (Map<String, Object> fila : filas) {
            if (((Number) fila.get("version_esquema")).intValue() < SCHEMA_VERSION) continue;
            if (juego == GameType.QUIZ) {
                try {
                    if (!quizValido(json.readTree((String) fila.get("contenido")), items)) continue;
                } catch (JsonProcessingException ex) {
                    continue;
                }
            }
            UUID id = (UUID) fila.get("id");
            if (scopeId != null) {
                UUID guardado = jdbc.queryForObject("""
                        SELECT COALESCE(leccion_id, nivel_id) FROM variantes_actividad WHERE id = ?
                        """, UUID.class, id);
                if (!scopeId.equals(guardado)) {
                    continue;
                }
            }
            // La clave de respuesta existe en BD pero nunca se expone en este DTO publico.
            String claves = jdbc.queryForObject(
                    "SELECT claves_respuesta::text FROM variantes_actividad WHERE id = ?", String.class, id);
            if (juego == GameType.QUIZ && respuestasConcentradas(claves, items)) continue;
            Set<UUID> guardadas;
            if (contexto == ContextType.REPASO) {
                guardadas = new HashSet<>();
                try {
                    JsonNode nodo = json.readTree(claves).path("sourceVersionIds");
                    nodo.forEach(v -> guardadas.add(UUID.fromString(v.asText())));
                } catch (JsonProcessingException | IllegalArgumentException ex) {
                    guardadas.clear();
                }
            } else {
                guardadas = new HashSet<>(jdbc.queryForList(
                        "SELECT version_leccion_id FROM variantes_fuentes WHERE variante_id = ?", UUID.class, id));
            }
            if (guardadas.equals(new HashSet<>(fuentes))) {
                return new Variant(id, juego, (String) fila.get("contenido"), claves, fuentes);
            }
        }
        return null;
    }

    private List<String> contenidoAprobado(List<UUID> versiones) {
        List<String> fragmentos = new ArrayList<>();
        for (UUID version : versiones) {
            Map<String, Object> fila = jdbc.queryForMap("""
                    SELECT concepto->'pantalla'->>'texto' AS concepto,
                           ejemplo->'pantalla'->>'texto' AS ejemplo,
                           puntos_clave->'pantalla'->>'texto' AS reflexion
                    FROM versiones_leccion WHERE id = ?
                    """, version);
            fragmentos.add(String.valueOf(fila.get("concepto")));
            fragmentos.add(String.valueOf(fila.get("ejemplo")));
            fragmentos.add(String.valueOf(fila.get("reflexion")));
        }
        return fragmentos;
    }

    private void validar(GenerationDraft borrador, GenerationRequest peticion) {
        if (borrador == null || borrador.publicContentJson() == null || borrador.answerKeyJson() == null
                || borrador.sourceVersionIds() == null) {
            throw noDisponible(null);
        }
        try {
            JsonNode publico = json.readTree(borrador.publicContentJson());
            JsonNode claves = json.readTree(borrador.answerKeyJson());
            if (publico == null || claves == null || !publico.isObject() || !claves.isObject()) {
                throw noDisponible(null);
            }
            // La clave de respuesta jamás puede viajar en el contenido publico.
            if (publico.toString().contains("correctIndex") || publico.toString().contains("answerKey")) {
                throw noDisponible(null);
            }
            int esperados = peticion.itemCount();
            switch (peticion.gameType()) {
                case QUIZ -> {
                    if (!quizValido(publico, esperados)) throw noDisponible(null);
                }
                case SOPA, AHORCADO -> {
                    String campo = peticion.gameType() == GameType.SOPA ? "words" : "terms";
                    JsonNode terminos = publico.get(campo);
                    if (terminos == null || !terminos.isArray() || terminos.size() != esperados) {
                        throw noDisponible(null);
                    }
                    Set<String> vistos = new HashSet<>();
                    for (JsonNode termino : terminos) {
                        String valor = termino.path("word").asText(termino.path("term").asText());
                        String pista = termino.path("hint").asText();
                        if (valor.length() < 3 || pista.isBlank() || pista.equalsIgnoreCase(valor)
                                || !vistos.add(valor.toUpperCase())) {
                            throw noDisponible(null);
                        }
                    }
                }
            }
            if (!new HashSet<>(borrador.sourceVersionIds()).equals(new HashSet<>(peticion.contentVersionIds()))) {
                throw noDisponible(null);
            }
            if (borrador.schemaVersion() < 1) {
                throw noDisponible(null);
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (JsonProcessingException | RuntimeException ex) {
            throw noDisponible(ex);
        }
    }

    private boolean quizValido(JsonNode publico, int esperados) {
        JsonNode preguntas = publico.path("questions");
        if (!preguntas.isArray() || preguntas.isEmpty() || (esperados > 0 && preguntas.size() != esperados)) return false;
        Set<String> idsPregunta = new HashSet<>();
        for (JsonNode pregunta : preguntas) {
            String preguntaId = pregunta.path("id").asText("");
            if (preguntaId.isBlank() || pregunta.path("prompt").asText("").isBlank()
                    || !idsPregunta.add(preguntaId)) return false;
            JsonNode opciones = pregunta.path("options");
            if (!opciones.isArray() || opciones.size() != 4) return false;
            Set<String> ids = new HashSet<>();
            Set<String> textos = new HashSet<>();
            for (JsonNode opcion : opciones) {
                String id = opcion.path("id").asText("");
                String texto = opcion.path("text").asText("").trim();
                if (id.isBlank() || texto.isBlank() || !ids.add(id) || !textos.add(texto)) return false;
            }
        }
        return true;
    }

    /** Una variante existente con todas las respuestas en la misma letra no vuelve a usarse. */
    private boolean respuestasConcentradas(String claves, int esperadas) {
        try {
            JsonNode respuestas = json.readTree(claves).path("answers");
            if (!respuestas.isArray() || respuestas.size() != esperadas) return true;
            int primera = respuestas.get(0).asInt(-1);
            boolean concentradas = true;
            for (JsonNode respuesta : respuestas) {
                if (!respuesta.isInt() || respuesta.asInt() < 0 || respuesta.asInt() > 3) return true;
                if (respuesta.asInt() != primera) concentradas = false;
            }
            return respuestas.size() >= 4 && concentradas;
        } catch (JsonProcessingException ex) {
            return true;
        }
    }

    /** Reordena las opciones y su clave privada juntas; la corrección no depende del patrón del modelo. */
    private GenerationDraft distribuirRespuestas(GenerationDraft borrador) {
        try {
            ObjectNode publico = (ObjectNode) json.readTree(borrador.publicContentJson());
            ObjectNode claves = (ObjectNode) json.readTree(borrador.answerKeyJson());
            ArrayNode preguntas = (ArrayNode) publico.path("questions");
            ArrayNode respuestas = (ArrayNode) claves.path("answers");
            if (respuestas.size() != preguntas.size()) throw noDisponible(null);
            int inicio = ThreadLocalRandom.current().nextInt(4);
            for (int i = 0; i < preguntas.size(); i++) {
                JsonNode indice = respuestas.get(i);
                if (!indice.isInt() || indice.asInt() < 0 || indice.asInt() > 3) throw noDisponible(null);
                ObjectNode pregunta = (ObjectNode) preguntas.get(i);
                ArrayNode originales = (ArrayNode) pregunta.path("options");
                JsonNode correcta = originales.get(indice.asInt()).deepCopy();
                List<JsonNode> incorrectas = new ArrayList<>();
                for (int j = 0; j < originales.size(); j++) {
                    if (j != indice.asInt()) incorrectas.add(originales.get(j).deepCopy());
                }
                Collections.shuffle(incorrectas);
                int nuevaPosicion = (i + inicio) % 4;
                ArrayNode opciones = json.createArrayNode();
                for (int j = 0, k = 0; j < 4; j++) {
                    opciones.add(j == nuevaPosicion ? correcta : incorrectas.get(k++));
                }
                pregunta.set("options", opciones);
                respuestas.set(i, json.getNodeFactory().numberNode(nuevaPosicion));
            }
            return new GenerationDraft(publico.toString(), claves.toString(),
                    borrador.sourceVersionIds(), borrador.schemaVersion(), borrador.modelId());
        } catch (JsonProcessingException ex) {
            throw noDisponible(ex);
        }
    }

    private ApiException noDisponible(Exception causa) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GENERATION_UNAVAILABLE",
                "La actividad no está disponible en este momento.");
    }

    private String contexto(ContextType contexto) {
        return switch (contexto) {
            case LECCION -> "leccion";
            case DESAFIO_NIVEL -> "desafio_nivel";
            case REPASO -> "repaso";
        };
    }
}
