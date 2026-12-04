# EticaDev-Backend

Diseño físico PostgreSQL, migraciones Flyway y pruebas de esquema (responsabilidad del Integrante 1).

## Qué contiene

- `src/main/resources/db/migration/V1..V9__*.sql`: modelo v6 de **22 tablas** migrado en orden, más la carga idempotente del catálogo educativo oficial v1 (V9 ajusta el tipo de actividad final por lección).
- `src/main/resources/application-db.yml`: configuración Flyway/Datasource para la app Spring Boot del Integrante 3 (sin credenciales).
- `src/test/java/com/eticadev/db/`: pruebas con **PostgreSQL 16 real** vía Testcontainers.
- `docs/db/`: kit de especificación, DBML v6 sincronizado, auditoría de relaciones, inventario de FKs/índices y notas de ejecución.

## Ejecutar pruebas

Requiere Java 21, Maven 3.9+ y Docker:

```powershell
mvn test
```

No se usan H2 ni suposiciones sobre compatibilidad: las restricciones se verifican contra PostgreSQL real.

## Limitaciones conocidas (seguridad)

- **Ventana residual del access JWT:** el access token vive 15 minutos y es stateless. `logout` y el cambio de contraseña revocan la sesión/familia en la base de datos, pero un access token ya emitido sigue siendo aceptado por el resource server hasta que expira (no se consulta la revocación en cada petición). Es una limitación conocida y caracterizada con el test `DEL-08` (`AuthIntegrationTest.accessJwtEmitidoSigueVigenteHastaExpirarTrasRestringirLaCuenta`). Mitigaciones usadas: el access dura solo 15 min y el `refresh` (7 días) sí se revoca de inmediato.

## Límites

Se siembran las 16 lecciones oficiales con sus 48 pantallas, 4 desafíos y 109 términos; no se siembran textos legales, responsables, plazos legales ni credenciales. El contenido está pendiente de aprobación académica y no incluye preguntas ni cuadrículas generadas. Java de `auth/`, `users/`, `ai/`, controladores y DTOs pertenecen al Integrante 3 y no se modifican aquí.

Detalle técnico y discrepancias con el OpenAPI: [`docs/db/README.md`](docs/db/README.md). Contenido educativo cargado: [`docs/db/CONTENIDO_EDUCATIVO.md`](docs/db/CONTENIDO_EDUCATIVO.md). Evidencia de ejecución: [`docs/db/EVIDENCIAS.md`](docs/db/EVIDENCIAS.md). Entrega al Integrante 3: [`docs/db/ENTREGA_INTEGRANTE3.md`](docs/db/ENTREGA_INTEGRANTE3.md).
