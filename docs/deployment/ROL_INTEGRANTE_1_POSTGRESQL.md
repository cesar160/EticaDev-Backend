# Integrante 1 — Entrega PostgreSQL para Railway

## Qué debes hacer (y qué no)

Tu objetivo es que el PostgreSQL **real** de Railway sea reproducible, con las 22 tablas v6, semillas oficiales y restricciones probadas. Tú gestionas el servicio de datos y sus evidencias. **El Integrante 3 conecta su Spring Boot a él.**

### Procedimiento de trabajo

1. Localizar en `EticaDev-Backend` las migraciones reales ya finalizadas, y revisar qué scripts de carga educativa fueron integrados.
2. Crear PR de `feature/databas` hacia `develop` (o rama acordada) sólo cuando CI/Testcontainers esté en verde. No repetir scripts `V1`-`V7` si ya existen ni reescribir versiones aplicadas.
3. Verificar con I3 que la versión de PostgreSQL Railway y los SQL son compatibles. Si la instancia tiene versión distinta de tu máquina, comprobar migraciones en la versión de Railway antes del despliegue.
4. Crear un servicio PostgreSQL privado en el MISMO proyecto y entorno Railway que Spring Boot usará.
5. Ayudar a I3 a referenciar `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD` en Railway, sin enviar contraseñas en mensajes.
6. Tras despliegue del backend, revisar `flyway_schema_history`, datos de catálogo e integridad mediante la vista Database o `railway connect`.
7. Hacer capturas de Railway/Flyway/cantidad de filas **sin información secreta** para el reporte del profesor.
8. Revisar respaldo manual/programado y anotar cómo se recuperaría el servicio. No probar restauración destructiva en el servicio demo compartido sin acordarlo.

### Criterio de terminado

- Flyway aplicó migraciones en el servicio remoto (evidencia real, no sólo un archivo `.sql`).
- Existe el contenido v1 aprobado: 4 niveles, 16 lecciones, 16 versiones, 10 insignias, 48 contenidos estructurados dentro de sus versiones.
- Un reinicio de la API no borra las filas, no reejecuta semillas con duplicaciones.
- El servicio PostgreSQL sigue privado y el I3 puede consultar a través de Spring Boot.
- Pruebas y resultados reales se registran en `docs/deployment/` sin secretos.

### ¿Qué pasa con las 48 pantallas?

No crear una tabla `pantallas` por el simple número 48. Revisar la estructura `contenidos` (JSONB) de cada versión aprobada. El Integrante 3 devolverá esas tres unidades por lección mediante los endpoints OpenAPI, y Groq generará preguntas basadas en el contenido persistido.
