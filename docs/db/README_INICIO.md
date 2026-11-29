# ÉticaDev — Kit PostgreSQL v2 para el Integrante 1

Este paquete reemplaza **solo en la parte PostgreSQL** al kit anterior: el modelo v5 de 19 tablas no era suficiente para la API de sesiones y evaluación.

## Empieza por aquí

1. Leer `AGENTS_POSTGRESQL.md` y `ESPECIFICACION_POSTGRESQL.md`.
2. Leer `modelo-bd-v6.dbml` (22 tablas) y `openapi.yaml` (contrato de aplicaciones).
3. Copiar `PROMPT_INICIO_IA.md` a la IA que implementará la BD en la rama `feature/database` del repositorio backend.
4. Implementar migraciones Flyway en `src/main/resources/db/migration` y pruebas Testcontainers.
5. No modificar Java ajeno ni archivos de IA Groq, salvo PR coordinado.

## Jerarquía

- Reglas de producto: `REGLAS_CONFIRMADAS.md`.
- Especificación operativa de PostgreSQL: `ESPECIFICACION_POSTGRESQL.md` y `modelo-bd-v6.dbml`.
- API pública: `openapi.yaml` (formato de solicitudes/respuestas).
- Datos legales o textos educativos no proporcionados: `INSUMOS_EXTERNOS_Y_PUBLICACION.md`; no inventarlos.

## Estado real

**Son especificaciones listas para implementar, no migraciones ya realizadas ni pruebas ya ejecutadas.** Se identifican propuestas técnicas nuevas para que nadie las confunda con decisiones históricas aprobadas.
