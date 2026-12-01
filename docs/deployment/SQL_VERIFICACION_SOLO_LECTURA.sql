-- CONSULTAS DE COMPROBACIÓN; ejecutar con acceso autorizado, sólo lectura.
-- Adaptar si el SQL realmente implementado difiere del DBML de referencia.

-- Migraciones aplicadas y su estado
SELECT installed_rank, version, description, success
FROM flyway_schema_history ORDER BY installed_rank;

-- Conteos de catálogo tras seeds aprobados (esperado 4 / 16 / >=16 / 10)
SELECT count(*) AS total_niveles FROM niveles;
SELECT count(*) AS total_lecciones FROM lecciones;
SELECT count(*) AS total_versiones FROM versiones_leccion;
SELECT count(*) AS total_insignias FROM insignias;

-- Confirmación de tablas de negocio y soporte (Flyway aparecerá aparte)
SELECT table_name FROM information_schema.tables
WHERE table_schema='public' AND table_type='BASE TABLE'
ORDER BY table_name;

-- No incluir SELECT de usuarios, sesiones ni secretos en evidencias públicas.
