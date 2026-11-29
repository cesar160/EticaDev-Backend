package com.eticadev.db;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifica la carga del catálogo educativo oficial v1 sobre PostgreSQL real. */
@Testcontainers
class ContenidoEducativoTest extends PostgresBaseTest {

    @Test
    void cargaLosConteosOficialesDelCatalogo() throws SQLException {
        assertEquals(4L, countLong("SELECT count(*) FROM niveles"));
        assertEquals(16L, countLong("SELECT count(*) FROM lecciones"));
        assertEquals(16L, countLong("SELECT count(*) FROM versiones_leccion"));
        assertEquals(48L, countLong(
                "SELECT count(*) FROM ("
                        + "SELECT concepto->'pantalla' AS p FROM versiones_leccion "
                        + "UNION ALL SELECT ejemplo->'pantalla' FROM versiones_leccion "
                        + "UNION ALL SELECT puntos_clave->'pantalla' FROM versiones_leccion) s "
                        + "WHERE p IS NOT NULL"));
        assertEquals(10L, countLong("SELECT count(*) FROM insignias"));
        assertEquals(4L, countLong("SELECT count(*) FROM variantes_actividad "
                + "WHERE contenido->>'origen' = 'catalogo_oficial'"));
        assertEquals(32L, countLong(
                "SELECT coalesce(sum(jsonb_array_length(contenido->'reactivos')), 0) "
                        + "FROM variantes_actividad WHERE contenido->>'origen' = 'catalogo_oficial'"));
        assertEquals(109L, countLong(
                "SELECT coalesce(sum(jsonb_array_length(puntos_clave->'banco_terminos')), 0) "
                        + "FROM versiones_leccion"));
        assertEquals(109L, countLong(
                "SELECT count(DISTINCT (t->>'leccion_codigo', t->>'termino')) "
                        + "FROM versiones_leccion v, jsonb_array_elements(v.puntos_clave->'banco_terminos') t"));
    }

    @Test
    void nivelesEInsigniasUsanLosDatosOficialesDelPaquete() throws SQLException {
        assertEquals("Fundamentos Éticos", queryString("SELECT titulo FROM niveles WHERE orden = 1"));
        assertEquals("Derechos Digitales y Legislación", queryString("SELECT titulo FROM niveles WHERE orden = 2"));
        assertEquals("Desarrollo Responsable", queryString("SELECT titulo FROM niveles WHERE orden = 3"));
        assertEquals("Decisiones Éticas Profesionales", queryString("SELECT titulo FROM niveles WHERE orden = 4"));

        // El catálogo oficial reordena "Respuesta impecable" al tercer lugar.
        assertEquals("BDG_06", queryString("SELECT id FROM insignias WHERE orden_visual = 3"));
        assertEquals("Respuesta impecable", queryString("SELECT nombre FROM insignias WHERE orden_visual = 3"));
        assertEquals("BDG_03", queryString("SELECT id FROM insignias WHERE orden_visual = 4"));
        assertEquals("BDG_04", queryString("SELECT id FROM insignias WHERE orden_visual = 5"));
        assertEquals("BDG_05", queryString("SELECT id FROM insignias WHERE orden_visual = 6"));
        assertEquals("Obtener 5 de 5 aciertos en el primer intento de una actividad de lección.",
                queryString("SELECT descripcion FROM insignias WHERE id = 'BDG_06'"));
        assertEquals("respuesta_impecable",
                queryString("SELECT regla_desbloqueo FROM insignias WHERE id = 'BDG_06'"));
        assertEquals(10L, countLong("SELECT count(DISTINCT regla_desbloqueo) FROM insignias"));
    }

    @Test
    void cadaLeccionTieneUnaVersionVigenteConTresPantallasYFuentes() throws SQLException {
        assertEquals(16L, countLong(
                "SELECT count(*) FROM lecciones l JOIN versiones_leccion v "
                        + "ON v.id = l.version_vigente_id AND v.leccion_id = l.id "
                        + "WHERE v.numero_version = 1 AND jsonb_exists(concepto, 'pantalla') "
                        + "AND jsonb_exists(concepto, 'objetivo') AND jsonb_exists(concepto, 'fuentes') "
                        + "AND jsonb_exists(ejemplo, 'caso_para_actividad') AND jsonb_exists(ejemplo, 'pantalla') "
                        + "AND jsonb_exists(puntos_clave, 'banco_terminos') "
                        + "AND jsonb_exists(puntos_clave, 'pantalla')"));
        assertEquals(16L, countLong(
                "SELECT count(*) FROM versiones_leccion WHERE concepto->'pantalla'->>'tipo' = 'concepto' "
                        + "AND ejemplo->'pantalla'->>'tipo' = 'ejemplo' "
                        + "AND puntos_clave->'pantalla'->>'tipo' = 'reflexion'"));
        assertEquals(0L, countLong(
                "SELECT count(*) FROM lecciones WHERE version_vigente_id IS NULL"));
        assertEquals("¿Qué es la ética en el desarrollo de software?",
                queryString("SELECT titulo FROM lecciones WHERE id IN ("
                        + "SELECT leccion_id FROM versiones_leccion WHERE concepto->>'codigo' = 'N1-L1')"));
        assertEquals("La ética detrás del código",
                queryString("SELECT concepto->'pantalla'->>'titulo' FROM versiones_leccion "
                        + "WHERE concepto->>'codigo' = 'N1-L1'"));
        assertEquals("ACM2018", queryString(
                "SELECT concepto->'referencias'->>0 FROM versiones_leccion WHERE concepto->>'codigo' = 'N1-L1'"));
        assertTrue(countLong(
                "SELECT jsonb_array_length(concepto->'fuentes') FROM versiones_leccion "
                        + "WHERE concepto->>'codigo' = 'N1-L2'") >= 2,
                "Las fuentes deben resolverse desde el catálogo de fuentes");
        assertEquals("Ética", queryString(
                "SELECT puntos_clave->'conceptos_clave'->0->>'termino' FROM versiones_leccion "
                        + "WHERE concepto->>'codigo' = 'N1-L1'"));
        assertEquals("ETICA", queryString(
                "SELECT puntos_clave->'banco_terminos'->0->>'palabra_juego' FROM versiones_leccion "
                        + "WHERE concepto->>'codigo' = 'N1-L1'"));
    }

    @Test
    void desafiosGuardanEspecificacionSinRespuestasYReferencianCuatroLecciones() throws SQLException {
        assertEquals(16L, countLong(
                "SELECT count(*) FROM variantes_actividad va JOIN variantes_fuentes vf "
                        + "ON vf.variante_id = va.id WHERE va.contenido->>'origen' = 'catalogo_oficial'"));
        assertEquals(0L, countLong(
                "SELECT count(*) FROM variantes_actividad WHERE contenido->>'origen' = 'catalogo_oficial' "
                        + "AND claves_respuesta <> '{}'::jsonb"));
        assertEquals(4L, countLong(
                "SELECT count(*) FROM variantes_actividad WHERE contenido->>'origen' = 'catalogo_oficial' "
                        + "AND contexto_tipo = 'desafio_nivel' AND tipo_juego = 'quiz' "
                        + "AND jsonb_array_length(contenido->'reactivos') = 8 "
                        + "AND contenido->'evaluacion'->>'aciertos_para_aprobar' = '6'"));
        assertEquals("La aplicación de la universidad", queryString(
                "SELECT contenido->>'titulo' FROM variantes_actividad "
                        + "WHERE contenido->>'codigo' = 'N1-DESAFIO'"));
        assertEquals("generadas_por_groq_y_validadas_por_backend", queryString(
                "SELECT contenido->'reactivos'->0->>'respuestas_publicas' FROM variantes_actividad "
                        + "WHERE contenido->>'codigo' = 'N1-DESAFIO'"));
    }

    @Test
    void recargarElCatalogoNoDuplicaNiModificaVersionesPublicadas() throws SQLException {
        String antes = queryString(
                "SELECT string_agg(id::text || ':' || md5(concepto::text), '|' ORDER BY id) FROM versiones_leccion");
        long lecciones = countLong("SELECT count(*) FROM lecciones");
        long terminos = countLong(
                "SELECT coalesce(sum(jsonb_array_length(puntos_clave->'banco_terminos')), 0) FROM versiones_leccion");

        ejecutarFuncion("SELECT cargar_catalogo_educativo_oficial()");
        ejecutarFuncion("SELECT cargar_catalogo_educativo_oficial()");

        assertEquals(lecciones, countLong("SELECT count(*) FROM lecciones"));
        assertEquals(terminos, countLong(
                "SELECT coalesce(sum(jsonb_array_length(puntos_clave->'banco_terminos')), 0) FROM versiones_leccion"));
        assertEquals(antes, queryString(
                "SELECT string_agg(id::text || ':' || md5(concepto::text), '|' ORDER BY id) FROM versiones_leccion"),
                "Las versiones publicadas son inmutables");
        assertEquals(16L, countLong("SELECT count(*) FROM lecciones WHERE version_vigente_id IS NOT NULL"));
    }

    @Test
    void consultaRepresentativaDeSpringBootDevuelveElContenidoVigente() throws SQLException {
        assertEquals(16L, countLong(
                "SELECT count(*) FROM niveles n "
                        + "JOIN lecciones l ON l.nivel_id = n.id "
                        + "JOIN versiones_leccion v ON v.id = l.version_vigente_id AND v.leccion_id = l.id "
                        + "WHERE n.activo AND l.activo AND v.numero_version = 1 "
                        + "AND v.concepto->>'objetivo' IS NOT NULL"));
        assertEquals("Explicar cómo las decisiones técnicas implican responsabilidades frente a otras personas.",
                queryString(
                        "SELECT v.concepto->>'objetivo' FROM niveles n "
                                + "JOIN lecciones l ON l.nivel_id = n.id "
                                + "JOIN versiones_leccion v ON v.id = l.version_vigente_id "
                                + "WHERE n.orden = 1 AND l.posicion = 1"));
        assertEquals("Comprende los principios éticos que guían las decisiones en el desarrollo de software.",
                queryString("SELECT descripcion FROM niveles WHERE orden = 1"));
        assertEquals(3L, countLong(
                "SELECT count(*) FROM (SELECT id FROM insignias ORDER BY orden_visual LIMIT 3) t"));
    }
}
