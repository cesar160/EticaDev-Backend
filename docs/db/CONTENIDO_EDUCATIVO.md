# Contenido educativo oficial v1 — integración en PostgreSQL v6

Fuente: `docs/db/contenido/EticaDev_Contenido_Educativo_Definitivo_v1.json` (paquete v1) e `EticaDev_Contenido_Instrucciones_Integracion_v1.md`. Migración: `src/main/resources/db/migration/V8__contenido_educativo_oficial.sql`.

**Estado del contenido:** `contenido_redactado_completo_pendiente_de_aprobacion_academica_y_publicacion`. La carga NO afirma aprobación docente, vigencia normativa ni licencias de ilustraciones; tampoco genera preguntas de quiz ni cuadrículas de sopa de letras.

## IDs deterministas y sin tablas nuevas

No se crearon tablas: se usan las columnas JSONB previstas en el modelo v6.

| Elemento | Destino | Identificador |
|---|---|---|
| 4 niveles | `niveles` (filas de V7, actualizadas) | `00000000-0000-4000-8000-00000000000{1..4}` (por `orden`). |
| 16 lecciones | `lecciones` | `uuid5(NAMESPACE_URL, 'eticadev:leccion:<codigo>')`; p. ej. `N1-L1` → `d5e66806-11ef-5552-b301-dfc1f31100d2`. |
| 16 versiones v1 | `versiones_leccion` | `uuid5(NAMESPACE_URL, 'eticadev:version:<codigo>:v1')`; `numero_version = 1`. |
| 48 pantallas | 3 JSONB por versión (ver abajo) | Embebidas en `concepto`, `ejemplo` y `puntos_clave`. |
| 4 desafíos | `variantes_actividad` como **variante fuente del catálogo** | `uuid5(NAMESPACE_URL, 'eticadev:desafio:<codigo>')`; `contenido->>'origen' = 'catalogo_oficial'`. |
| Fuentes de los desafíos | `variantes_fuentes` | 4 filas por desafío → las 4 versiones vigentes del nivel. |
| 109 términos | `versiones_leccion.puntos_clave->'banco_terminos'` | Agrupados por `leccion_codigo` (6–8 por lección). |
| 10 insignias | `insignias` (filas de V7, actualizadas) | IDs `BDG_01`..`BDG_10`; `regla_desbloqueo` = `codigo` oficial. |

## Mapeo de JSONB por versión de lección

- `concepto`: pantalla 1 (`concepto->'pantalla'`, `tipo = 'concepto'`) + `objetivo` (objetivo de aprendizaje), `nivel_objetivo` (objetivo del nivel, que el modelo v6 no tiene columna propia), `referencias` (códigos), `fuentes` (detalle resuelto del catálogo `fuentes`), `duracion_estimada_minutos`, `idioma`, `nivel_dificultad`, `nota_editorial` y `version_contenido`.
- `ejemplo`: pantalla 2 (`tipo = 'ejemplo'`) + `caso_para_actividad` + reglas de `evaluacion` (5 reactivos, mínimo 4, +100 XP, etc.).
- `puntos_clave`: pantalla 3 (`tipo = 'reflexion'`) + `conceptos_clave` (glosario con definición y pista de ahorcado), `evidencias_de_aprendizaje` (competencias) y `banco_terminos` (términos con `palabra_juego`, `apto_sopa` y `apto_ahorcado`).

Los 4 desafíos guardan en `variantes_actividad.contenido` el caso integrador, los 8 `reactivos` con sus `objetivo_evaluado`, la configuración de evaluación, la insignia y la restricción de acceso. `claves_respuesta = '{}'`: las opciones y la clave correcta las genera Groq y las valida el backend antes de publicar una variante.

## Insignias: correspondencia con el catálogo oficial

El catálogo oficial reordena tres insignias respecto al catálogo anterior; se conservan los IDs `BDG_*` para no romper referencias futuras:

| `codigo` oficial | ID | `orden_visual` |
|---|---|---|
| `primer_paso` | BDG_01 | 1 |
| `raices_eticas` | BDG_02 | 2 |
| `respuesta_impecable` | BDG_06 | 3 |
| `buen_criterio` | BDG_03 | 4 |
| `mente_responsable` | BDG_04 | 5 |
| `etica_en_accion` | BDG_05 | 6 |
| `aprendiz_dedicado` | BDG_07 | 7 |
| `gran_avance` | BDG_08 | 8 |
| `mente_versatil` | BDG_09 | 9 |
| `maestria_eticadev` | BDG_10 | 10 |

El cambio de orden se hace en dos fases dentro de la función para no violar `UNIQUE(orden_visual)`.

## Idempotencia y versiones

La migración llama a `cargar_catalogo_educativo_oficial()`, que puede ejecutarse repetidamente:

- `niveles`, `lecciones`, `insignias`: `ON CONFLICT (id) DO UPDATE` (metadatos oficiales).
- `versiones_leccion`: `ON CONFLICT (id) DO NOTHING` (versión 1 inmutable; no se reescribe el JSONB).
- `lecciones.version_vigente_id`: se asigna sólo si está `NULL` (`UPDATE ... WHERE version_vigente_id IS NULL`), de modo que una versión posterior publicada nunca se rebaja a la v1.
- `variantes_actividad` y `variantes_fuentes`: `ON CONFLICT DO NOTHING` (PK y PK compuesta).
- Los IDs son deterministas: repetir la carga no crea filas nuevas.

## Consultas para Spring Boot

```sql
-- Catálogo de lecciones con contenido vigente (una fila por lección).
SELECT n.orden, l.posicion, l.titulo,
       v.id AS version_id,
       v.concepto->>'objetivo' AS objetivo,
       v.concepto->'pantalla'->>'texto' AS texto_concepto,
       v.ejemplo->'pantalla'->>'texto' AS texto_ejemplo,
       v.puntos_clave->'pantalla'->>'texto' AS texto_reflexion
FROM niveles n
JOIN lecciones l ON l.nivel_id = n.id
JOIN versiones_leccion v
  ON v.id = l.version_vigente_id AND v.leccion_id = l.id
WHERE n.activo AND l.activo
ORDER BY n.orden, l.posicion;

-- Términos disponibles para juegos de una lección aprobada.
SELECT t->>'termino' AS termino, t->>'palabra_juego' AS palabra,
       t->>'pista_ahorcado' AS pista,
       (t->>'apto_sopa')::boolean AS apto_sopa,
       (t->>'apto_ahorcado')::boolean AS apto_ahorcado
FROM versiones_leccion v,
     jsonb_array_elements(v.puntos_clave->'banco_terminos') t
WHERE v.id = :versionVigenteId;

-- Especificación del desafío (sin respuestas) y sus cuatro fuentes.
SELECT va.contenido, array_agg(vl.id) AS versiones_fuente
FROM variantes_actividad va
JOIN variantes_fuentes vf ON vf.variante_id = va.id
JOIN versiones_leccion vl ON vl.id = vf.version_leccion_id
WHERE va.contenido->>'origen' = 'catalogo_oficial'
  AND va.contenido->>'nivel_codigo' = 'N1'
GROUP BY va.id;
```

Una entidad JPA puede mapear `concepto`, `ejemplo` y `puntos_clave` como `String`/`JsonNode` y parsear esas claves; no se exponen `claves_respuesta` ni fuentes internas a Android/Web antes de la evaluación.

## Conteos cargados

4 niveles · 16 lecciones · 16 versiones · 48 pantallas · 4 desafíos · 32 reactivos · 10 insignias · 109 términos indexados · 16 relaciones desafío–versión fuente.
