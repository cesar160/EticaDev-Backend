# Guía detallada de despliegue — Integrante 3

## 1. Estado actual

**Listo para desplegar (código):**
- API Spring Boot 3.3.5 / Java 21 con los **35 paths / 37 operaciones** del OpenAPI v1.
- 98 pruebas JUnit pasan contra PostgreSQL 16 real (Testcontainers).
- Semilla de documentos DEMO y generador local en `scripts/`; generador determinista de actividades para probar sin Groq.
- Perfil `prod`, `Procfile`, `spring-boot-maven-plugin` y esta guía.

**Entorno local que se deja funcionando:**
- Backend: `http://localhost:8080` (PID anotado en la sesión; health `UP`).
- PostgreSQL Docker: contenedor `eticadev-db`, base `eticadev`, usuario/clave `eticadev`.
- Migraciones V1–V8 aplicadas; documentos legales sembrados como **DEMO** (`1.0.0-demo`, aviso académico visible, marcadores ilustrativos) y cuentas ficticias (`@ejemplo.com`).

**Pendiente antes de producción (externo):**
1. Credenciales de Railway y PostgreSQL.
2. `ETICADEV_JWT_SECRET` real (≥32 bytes).
3. Dominio/CORS de la Web (Integrante 2).
4. Módulo `com.eticadev.ai` del Integrante 2 + `GROQ_API_KEY` (hoy: 503 controlado).
5. Textos legales **aprobados** y las cinco variables de aprobación (responsable, domicilio, correo ARCO, proveedores, revisión legal); sin ellas `prod` bloquea registro y entrega de documentos. Ver `docs/INTEGRACION_LEGAL_I3.md`.
6. Ratificación formal de TTL/XP (15 min, 7 días, 30 min, +20 XP por ámbito).
7. Merge a `main`: lo hace manualmente el equipo. El trabajo completo está en la rama local `feature/sb-12-legal-demo` (incluye SB-01..SB-12); `feat/database` remoto quedó en SB-10.

---

## 2. Generar el secreto JWT

En tu terminal (no en el repo):

```powershell
python -c "import secrets,base64; print(base64.b64encode(secrets.token_bytes(32)).decode())"
```

Copia el resultado y guárdalo solo en Railway → Variables → `ETICADEV_JWT_SECRET`.
`JwtConfig` lo decodifica desde Base64; si lo pones en texto plano debe tener ≥32 bytes.

---

## 3. Crear el proyecto en Railway

1. Entra a https://railway.app → **New Project** → **Empty Project**.
2. **New Service** → **Database** → **Add PostgreSQL**. Railway crea el servicio (por defecto se llama `Postgres`).
3. En ese servicio PostgreSQL, pestaña **Variables**, verás `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD` y `DATABASE_URL`.
4. **New Service** → **GitHub Repo** → selecciona `cesar160/EticaDev-Backend`.

> Si el repo no aparece o solo sale `main`, hay que publicar primero la rama:
> ```powershell
> git push origin feature/sb-10-contrato
> ```
> o fusionar las ramas SB en `main` localmente y hacer push de `main`.
> **No hice push: necesito tu autorización.**

---

## 4. Configurar variables del servicio backend

En el servicio backend → pestaña **Variables** → agrega una por una (plantilla: `railway.env.example`):

| Variable | Valor |
|---|---|
| `ETICADEV_DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `ETICADEV_DB_USER` | `${{Postgres.PGUSER}}` |
| `ETICADEV_DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `ETICADEV_JWT_SECRET` | El secreto generado en el paso 2 |
| `ETICADEV_CORS_ORIGINS` | URL de la Web (ej. `https://eticadev-web.up.railway.app`) |
| `ETICADEV_ARCO_RESPONSE_DAYS` | `0` (valor técnico; no plazo legal) |

> Ajusta el nombre `Postgres` si llamaste de otra forma al servicio de base de datos.
> `PORT` lo asigna Railway automáticamente; no lo definas.
> `GROQ_API_KEY` se agregará cuando I2 entregue el adaptador; hoy no se usa.

---

## 5. Health check y arranque

1. En el servicio backend → **Settings** → **Health Check Path** → `/actuator/health`.
2. Railway detecta Maven por el `pom.xml` y compila con Java 21.
3. El `Procfile` ejecuta:
   ```
   web: java -jar target/eticadev-backend-1.0.0-SNAPSHOT.jar --spring.profiles.active=prod
   ```
4. Al arrancar, Flyway aplica V1–V8 automáticamente (**22 tablas** + catálogo v8). No ejecutar migraciones a mano.
5. En `prod`, `spring.jpa.hibernate.ddl-auto=validate`, `clean-disabled=true`, `baseline-on-migrate=false`.

---

## 6. Verificación post-deploy

Con la URL pública que te da Railway:

```powershell
curl https://TU-BACKEND.up.railway.app/actuator/health
curl https://TU-BACKEND.up.railway.app/api/v1/app/rules
```

Esperado: `{"status":"UP"}` y las reglas (4 niveles, 5/4, 8/6, energía 4, XP 100/200/20).

Prueba directa con `curl` (no hay colección ni entorno externo):

```powershell
curl https://TU-BACKEND.up.railway.app/api/v1/legal/documents/current?type=TERMS
```

**Ojo:** en `prod`, `POST /auth/register` dará `503 LEGAL_NOT_PUBLISHED` hasta que se inserten documentos aprobados y se configuren las cinco variables de aprobación (ver paso 7).

---

## 7. Antes de abrir al público

1. **Documentos legales aprobados**: sustituir los marcadores `[[...]]` del paquete v1.0 por datos reales verificados, obtener autorización, fijar fecha de publicación e insertar versiones PUBLICADO con `hash_contenido` SHA-256 real. Configurar además responsable, domicilio, correo ARCO, proveedores y revisión legal. `scripts/seed-legal-demo.sql` contiene ejemplos **DEMO** y **no debe usarse en producción** (ver `docs/INTEGRACION_LEGAL_I3.md`).
2. **Responsable y canal ARCO reales**: sin datos inventados.
3. **Contenido educativo**: el catálogo v1 está cargado pero pendiente de aprobación académica; servirse como vigente, no presentarlo como aprobado.
4. **Ratificar convenciones** (JWT 15 min, refresh 7 días, sesión 30 min, +20 XP por juego/ámbito).
5. **Groq**: cuando I2 entregue `ai/`, crear el adaptador de `ActivityGenerationPort` y configurar `GROQ_API_KEY`. Hoy las sesiones de evaluación/juego devuelven 503 controlado si no hay variante persistida.

---

## 8. Solución de problemas

| Síntoma | Causa probable | Acción |
|---|---|---|
| App no arranca | `ETICADEV_DB_URL` mal formado o `ETICADEV_JWT_SECRET` corto | Revisar logs de Railway; la URL debe empezar con `jdbc:postgresql://` |
| `502` en la URL | Health check mal configurado | Confirmar `/actuator/health` |
| `401` en todo | Token vencido (15 min) o secreto rotado | Hacer login de nuevo |
| `409 STALE_LEGAL_DOCUMENT` al registrar | No hay documentos legales vigentes o se usa un DEMO fuera de `local` | Insertar documentos aprobados (paso 7) o usar perfil `local` para la demo |
| `503 LEGAL_NOT_PUBLISHED` | Falta aprobación legal en `prod` | Configurar las cinco variables `ETICADEV_LEGAL_*` con datos reales |
| `400 VALIDATION_ERROR` al registrar en demo | Correo no ficticio | Usar un dominio de `ETICADEV_DEMO_EMAIL_DOMAINS` |
| Error CORS desde la Web | `ETICADEV_CORS_ORIGINS` vacío o incorrecto | Poner el origen exacto de la Web |
| `503 GENERATION_UNAVAILABLE` | Sin módulo I2 / sin `GROQ_API_KEY` | Esperado hoy; no es un error de la API |
| `ddl-auto` create/update en logs | Perfil equivocado | Forzar `--spring.profiles.active=prod` en el `Procfile` |

---

## 9. Seguridad

- Ningún secreto en GitHub: ni en `application*.yml`, ni en tests, ni en logs.
- Los tokens JWT se validan por firma, expiración, issuer y audience.
- Nunca se entregan `answerKey`, `claves_respuesta`, hashes ni tokens de otros usuarios.
- Rotar `ETICADEV_JWT_SECRET` invalida todos los access tokens. Avísame si hay que hacerlo.
- La clave de Groq es exclusivamente de servidor; jamás en Android/Web.

---

## 10. Qué haré yo cuando des la orden

1. El merge a `main` lo hace manualmente el equipo; yo solo preparo y verifico las ramas.
2. Añadir el adaptador `ActivityGenerationPort` cuando I2 entregue `ai/`.
3. Ejecutar el despliegue por CLI si me das un token de Railway (o guiarte por la UI si prefieres hacerlo tú).
4. Verificar `/actuator/health`, `/api/v1/app/rules` y el flujo de registro con documentos legales reales.

**No necesito credenciales para dejar el código listo; sí para el paso 3 en adelante.**
