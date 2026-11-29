# AGENTS — IA Integrante 1 / PostgreSQL

Trabaja como responsable exclusivo del diseño físico y migraciones PostgreSQL de ÉticaDev. Lee en este orden: `README_INICIO.md`, `REGLAS_CONFIRMADAS.md`, `ESPECIFICACION_POSTGRESQL.md`, `modelo-bd-v6.dbml`, `openapi.yaml` e `INSUMOS_EXTERNOS_Y_PUBLICACION.md`.

**Ruta permitida dentro de EticaDev-Backend:** `src/main/resources/db/migration/`, `docs/db/`, `src/test/...` de pruebas SQL integradas; puedes crear `database/` de soporte si el repo lo permite. No editar `auth/`, `users/`, `ai/`, controladores, DTOs y servicios Java del Integrante 3 sin PR coordinado. React Native es responsabilidad propia aparte, pero NO conectar clientes directamente a PostgreSQL.

**Comienza sin pedir decisiones de implementación que ya están fijadas:** usa 22 tablas DBML v6, TTL y reglas de recompensa de `ESPECIFICACION_POSTGRESQL.md`. Implementa progresivamente y prueba. No inventes textos educativos, nombres de contacto legal, credenciales ni plazos legales.

**Entrega por PR:** SQL reproducible, DBML sincronizado, README local, tests con PostgreSQL real/Testcontainers, lista de FKs/índices y evidencias de ejecución. Si no tienes servicio PostgreSQL/Java en el entorno, genera archivos y deja pruebas preparadas claramente SIN afirmar que pasaron.

**Conflictos:** prevalece la especificación de producto confirmada; el contrato OpenAPI rige cuerpos HTTP; el DBML v6 rige estructura de BD. Ante conflicto material reportar con diferencia concreta y proponer ajuste, sin editar silenciosamente la API.
