# ÉticaDev — Paquete de despliegue Railway v1

Este paquete sirve para añadir una guía de despliegue a **ambos kits** sin modificar el código o borrar el trabajo ya realizado.

- `DEPLOYMENT_RAILWAY.md`: guía compartida en orden desde el proyecto vacío hasta las pruebas reales.
- `ROL_INTEGRANTE_1_POSTGRESQL.md`: responsabilidad del I1 (BD, migraciones, backups y evidencias).
- `ROL_INTEGRANTE_3_SPRING_BOOT.md`: responsabilidad del I3 (Spring Boot, Flyway, variables privadas, healthcheck).
- `PROMPT_IA_POSTGRESQL_DESPLIEGUE.md` y `PROMPT_IA_BACKEND_DESPLIEGUE.md`: instrucciones para sus IAs.
- `SQL_VERIFICACION_SOLO_LECTURA.sql`: consultas de revisión seguras.

Los ZIP actualizados v3 incorporan documentación en una carpeta `DESPLIEGUE_RAILWAY/` y preservan el resto de sus kits v2. **No se ha creado ningún recurso Railway** ni se han modificado repositorios. Las operaciones descritas requieren acceso al proyecto Railway y al backend real.

## Nota de integración en este repositorio

Los archivos anteriores son la guía original y usan `SPRING_DATASOURCE_*` como ejemplo. En el `main` integrado de ÉticaDev los nombres reales son `ETICADEV_DB_URL` / `ETICADEV_DB_USER` / `ETICADEV_DB_PASSWORD`; ver [`VARIABLES_RAILWAY_REFERENCIA.md`](VARIABLES_RAILWAY_REFERENCIA.md). Además, `main` ya contiene la API Spring Boot del Integrante 3 y su propia guía `DESPLEGUE_INTEGRANTE3.md`.

Estado real y pasos: [`ESTADO_Y_CHECKLIST.md`](ESTADO_Y_CHECKLIST.md). Consultas adaptadas al SQL implementado: [`VERIFICACION_RAILWAY.sql`](VERIFICACION_RAILWAY.sql).
