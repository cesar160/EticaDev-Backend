-- ÉticaDev — verificaciones SOLO LECTURA para el PostgreSQL desplegado en Railway.
-- Adaptado a las migraciones REALES V1..V8 del repositorio (no al DBML de referencia).
-- Ejecutar con acceso autorizado (railway connect postgres o vista Database).
-- NO incluir SELECT de usuarios, sesiones, tokens ni secretos en evidencias.

-- 1) Historial Flyway: se esperan 8 filas, success=true, versiones 1..8.
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;

-- 2) Tablas de negocio: exactamente 22 (excluye flyway_schema_history).
SELECT count(*) AS tablas_de_negocio
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
  AND table_name <> 'flyway_schema_history';

-- 3) Catálogos: 4 / 16 / 16 / 10.
SELECT
    (SELECT count(*) FROM niveles)                         AS niveles,
    (SELECT count(*) FROM lecciones)                       AS lecciones,
    (SELECT count(*) FROM versiones_leccion)               AS versiones,
    (SELECT count(*) FROM insignias)                       AS insignias;

-- 4) Las 48 pantallas están embebidas en tres columnas JSONB por versión.
SELECT count(*) AS pantallas
FROM (
    SELECT concepto->'pantalla'   AS p FROM versiones_leccion
    UNION ALL SELECT ejemplo->'pantalla'    FROM versiones_leccion
    UNION ALL SELECT puntos_clave->'pantalla' FROM versiones_leccion
) s
WHERE p IS NOT NULL;

-- 5) Banco de términos: 109, y desafíos con sus reactivos y fuentes.
SELECT
    (SELECT coalesce(sum(jsonb_array_length(puntos_clave->'banco_terminos')), 0)
       FROM versiones_leccion)                             AS terminos,
    (SELECT count(*) FROM variantes_actividad
      WHERE contenido->>'origen' = 'catalogo_oficial')     AS desafios,
    (SELECT coalesce(sum(jsonb_array_length(contenido->'reactivos')), 0)
       FROM variantes_actividad
      WHERE contenido->>'origen' = 'catalogo_oficial')     AS reactivos,
    (SELECT count(*) FROM variantes_actividad va
       JOIN variantes_fuentes vf ON vf.variante_id = va.id
      WHERE va.contenido->>'origen' = 'catalogo_oficial')  AS fuentes_desafio;

-- 6) Toda lección apunta a su versión 1 y ninguna queda sin versión vigente.
SELECT count(*) AS lecciones_con_version_vigente_valida
FROM lecciones l
JOIN versiones_leccion v
  ON v.id = l.version_vigente_id AND v.leccion_id = l.id
WHERE v.numero_version = 1;

-- 7) Niveles e insignias con el contenido oficial (sin PII).
SELECT orden, titulo FROM niveles ORDER BY orden;
SELECT orden_visual, id, nombre, regla_desbloqueo FROM insignias ORDER BY orden_visual;

-- 8) Muestra de contenido público de una lección (sólo texto educativo).
SELECT l.titulo,
       v.concepto->>'objetivo' AS objetivo,
       v.concepto->'pantalla'->>'titulo' AS pantalla_1,
       v.ejemplo->'pantalla'->>'titulo' AS pantalla_2,
       v.puntos_clave->'pantalla'->>'titulo' AS pantalla_3
FROM lecciones l
JOIN versiones_leccion v ON v.id = l.version_vigente_id
WHERE v.concepto->>'codigo' = 'N1-L1';

-- 9) Integridad referencial general: FKs, checks e índices siguen presentes.
SELECT
    (SELECT count(*) FROM information_schema.table_constraints
      WHERE constraint_schema='public' AND constraint_type='FOREIGN KEY') AS fks,
    (SELECT count(*) FROM information_schema.table_constraints
      WHERE constraint_schema='public' AND constraint_type='CHECK')       AS checks,
    (SELECT count(*) FROM pg_indexes
      WHERE schemaname='public' AND indexdef LIKE '%WHERE%')              AS indices_parciales;

-- Valores esperados: 8 migraciones | 22 tablas | 4/16/16/10 | 48 pantallas |
-- 109 términos | 4 desafíos | 32 reactivos | 16 fuentes | 16 versiones vigentes.
