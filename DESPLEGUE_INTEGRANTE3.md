# Despliegue del backend — Integrante 3

## Estado
API Spring Boot 3.3.5 / Java 21 con los **35 paths / 37 operaciones** del contrato `openapi.yaml`.
Las migraciones Flyway V1–V8 son propiedad del Integrante 1 y **no se editan aquí**.
El generador de IA real (`com.eticadev.ai`) es propiedad del Integrante 2; hoy existe un puerto
interno con adaptador "no disponible" (503 controlado) y dobles de prueba.

## Build y pruebas (local)
```powershell
mvn -B test
mvn -B package -DskipTests
```
Perfil por defecto: `local` (incluye `db`). Requiere Docker para Testcontainers en las pruebas.

## Perfiles
| Perfil | Uso |
|---|---|
| `local` | Desarrollo; PostgreSQL local configurable, datos de prueba, generador no disponible. |
| `test` | Pruebas con PostgreSQL real (Testcontainers) y generador falso. |
| `prod` | `ddl-auto=validate`, Flyway `clean-disabled`, health-check, CORS y secretos por entorno. |

## Variables de entorno (nunca en el repositorio)
| Variable | Uso | Obligatoria en prod |
|---|---|---|
| `ETICADEV_DB_URL` | JDBC de PostgreSQL | Sí |
| `ETICADEV_DB_USER` | Usuario PostgreSQL | Sí |
| `ETICADEV_DB_PASSWORD` | Contraseña PostgreSQL | Sí |
| `ETICADEV_JWT_SECRET` | Clave HMAC ≥32 bytes para access JWT | Sí |
| `GROQ_API_KEY` | Solo al conectar el adaptador real del Integrante 2 | No hoy |
| `ETICADEV_CORS_ORIGINS` | Orígenes permitidos separados por comas | No (vacío desactiva CORS) |
| `ETICADEV_ARCO_RESPONSE_DAYS` | Valor técnico de `responseDueAt`, **no plazo legal** | No (0 por defecto) |
| `PORT` / `SERVER_PORT` | Puerto HTTP (Railway inyecta `PORT`) | No (8080 por defecto) |

## Pasos para Railway (sin secretos en el repo)
1. Crear el proyecto y un servicio PostgreSQL en Railway.
2. Conectar el repositorio `EticaDev-Backend`. El `Procfile` lanza el perfil `prod`.
3. Configurar en Railway las variables de la tabla anterior (al menos DB y JWT).
4. Verificar `GET /actuator/health` → `{"status":"UP"}`.
5. Verificar `GET /api/v1/app/rules` sin token → 200 con las reglas.
6. Ejecutar pruebas funcionales Android/Web con las credenciales reales.

## Pendientes externos (no bloquean el código)
- Claves PostgreSQL, JWT y Groq reales.
- Textos legales definitivos, identidad del responsable y canal ARCO verificados.
- Aprobación académica del contenido educativo v1 (ya cargado, servido como vigente).
- Ratificación formal de convenciones nuevas: JWT 15 min, refresh 7 días, sesión 30 min y +20 XP por `(juego, ámbito)`.
- Adaptador del Integrante 2 para `ActivityGenerationPort`.

## Inconsistencias v6 documentadas (sin editar migraciones)
- Las descripciones del OpenAPI mencionan DBML v5; se usa v6 (22 tablas).
- `reviewUniquenessScope` figura como "sujeto a cierre"; se implementó `GAME_TYPE_AND_SCOPE`.
- Los triggers v6 prohiben `variantes_fuentes` en repaso; la trazabilidad se guarda dentro de
  `claves_respuesta` (privado del servidor).
- El contrato no define cabecera de plataforma; se usa `X-Client-Platform: android|web` con
  fallback por `User-Agent`.
