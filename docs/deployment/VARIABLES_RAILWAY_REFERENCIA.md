# Variables de Railway — nombres que realmente usa este repositorio

La guía genérica del paquete (`ROL_INTEGRANTE_3_SPRING_BOOT.md`) propone `SPRING_DATASOURCE_*`. **En `main` no se usan esos nombres**: `src/main/resources/application-db.yml` y `application-prod.yml` leen `ETICADEV_DB_*`. Configurar ambos esquemas sería confuso; usar esta tabla.

| Variable | Origen del valor | Observación |
|---|---|---|
| `ETICADEV_DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` | Reference Variable de la UI de Railway; no es un `.env`. |
| `ETICADEV_DB_USER` | `${{Postgres.PGUSER}}` | Sin copiar el valor. |
| `ETICADEV_DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` | Secreto; no imprimir en logs ni capturas. |
| `SPRING_PROFILES_ACTIVE` | `prod` | En `main` existe `application-prod.yml`; no hay perfil `demo` propio. |
| `ETICADEV_JWT_SECRET` | Secreto real ≥ 32 bytes | Obligatorio en `prod`; generarlo con un generador seguro, nunca inventarlo a mano. |
| `ETICADEV_DEMO_EMAIL_DOMAINS` | Dominios ficticios | Controla el modo demo de cuentas. |
| `ETICADEV_LEGAL_ALLOW_DRAFTS` / `ETICADEV_LEGAL_ALLOW_DEMO` | Según política acordada | `application-prod.yml` los fija en `false`; no habilitar en público sin revisión legal. |
| `GROQ_API_KEY` | Secreto real del proveedor | Sólo cuando I2 integre el adaptador `ActivityGenerationPort`. |

Puerto: `application-prod.yml` define `server.port: ${PORT:${SERVER_PORT:8080}}`. Railway inyecta `PORT`; **no** definir `PORT` manualmente. `application.yml` usa `SERVER_PORT:8080` para entornos locales.

Healthcheck: `/actuator/health` (actuator incluido y ruta permitida en `SecurityConfig`). Configurar ese path en Settings del servicio backend.

Flyway: habilitado en `application-db.yml` y `application-prod.yml`, `locations: classpath:db/migration`, `clean-disabled: true`, `ddl-auto: validate`. No aplicar migraciones a mano ni usar `flyway repair/clean/baseline` sin revisión y respaldo.

Referencia adicional: `DESPLEGUE_INTEGRANTE3.md` en la raíz del repositorio.
