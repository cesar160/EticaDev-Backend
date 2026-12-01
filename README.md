# EticaDev-Backend

Repositorio integrado: API Spring Boot (Integrante 3) + PostgreSQL v6 (Integrante 1). La rama `feature/deployment-railway-i1` añade el runbook de despliegue en Railway; las migraciones ya están fusionadas en `main`.

## Qué contiene

- `src/main/resources/db/migration/V1..V8__*.sql`: modelo v6 de **22 tablas** migrado en orden, más la carga idempotente del catálogo educativo oficial v1.
- `src/main/resources/application-db.yml`: configuración Flyway/Datasource para la app Spring Boot del Integrante 3 (sin credenciales).
- `src/test/java/com/eticadev/db/`: pruebas con **PostgreSQL 16 real** vía Testcontainers.
- `docs/db/`: kit de especificación, DBML v6 sincronizado, auditoría de relaciones, inventario de FKs/índices y notas de ejecución.
- `src/main/java/`: API Spring Boot del Integrante 3 (Flyway en arranque, healthcheck, perfiles y modo demo).
- `docs/deployment/`: guía y checklist de Railway, verificaciones SQL de solo lectura y variables reales del repo.

## Ejecutar pruebas

Requiere Java 21, Maven 3.9+ y Docker:

```powershell
mvn test
```

No se usan H2 ni suposiciones sobre compatibilidad: las restricciones se verifican contra PostgreSQL real.

## Límites

Se siembran las 16 lecciones oficiales con sus 48 pantallas, 4 desafíos y 109 términos; no se siembran textos legales, responsables, plazos legales ni credenciales. El contenido está pendiente de aprobación académica y no incluye preguntas ni cuadrículas generadas. El Java de `auth/`, `users/`, `ai/`, controladores y DTOs pertenece al Integrante 3; este cambio sólo documenta el despliegue.

Detalle técnico y discrepancias con el OpenAPI: [`docs/db/README.md`](docs/db/README.md). Contenido educativo cargado: [`docs/db/CONTENIDO_EDUCATIVO.md`](docs/db/CONTENIDO_EDUCATIVO.md). Evidencia de ejecución: [`docs/db/EVIDENCIAS.md`](docs/db/EVIDENCIAS.md). Entrega al Integrante 3: [`docs/db/ENTREGA_INTEGRANTE3.md`](docs/db/ENTREGA_INTEGRANTE3.md).

Despliegue Railway: [`docs/deployment/ESTADO_Y_CHECKLIST.md`](docs/deployment/ESTADO_Y_CHECKLIST.md) (estado real y pasos), [`VERIFICACION_RAILWAY.sql`](docs/deployment/VERIFICACION_RAILWAY.sql) y [`VARIABLES_RAILWAY_REFERENCIA.md`](docs/deployment/VARIABLES_RAILWAY_REFERENCIA.md). **No se ha desplegado en Railway**: faltan el proyecto/entorno, el PostgreSQL privado y las variables reales. La API ya existe en `main`.
