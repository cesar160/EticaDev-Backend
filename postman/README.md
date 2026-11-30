# Probar la API con Postman (sin Groq ni Railway)

Esta carpeta contiene todo para ejecutar los **35 paths / 37 operaciones** en local:

| Archivo | Uso |
|---|---|
| `EticaDev.postman_collection.json` | Colección con 57 peticiones organizadas en 8 carpetas (incluye respuestas esperadas y scripts que capturan tokens/IDs). |
| `EticaDev.postman_environment.json` | Entorno `ÉticaDev Local` con `baseUrl`, IDs de prueba y variables de token. |
| `seed-postman.sql` | Documentos legales **de demostración** necesarios para poder registrar usuarios. |
| `generate_collection.py` | Generador de los dos JSON (solo si quieres modificar la colección). |

> En el perfil `local` hay un generador determinista (`LocalDemoActivityGenerator`) que simula la IA.
> No usa `GROQ_API_KEY`, no se activa en `test` ni en `prod`, y permite probar evaluaciones y juegos completos.
> Cuando I2 entregue `com.eticadev.ai`, ese adaptador reemplaza al simulador.

## 1. Levantar PostgreSQL

```powershell
docker run --name eticadev-postman `
  -e POSTGRES_USER=eticadev -e POSTGRES_PASSWORD=eticadev -e POSTGRES_DB=eticadev `
  -p 5432:5432 -d postgres:16
```

## 2. Sembrar los documentos legales de prueba

```powershell
Get-Content postman\seed-postman.sql | docker exec -i eticadev-postman psql -U eticadev -d eticadev
```

Sin esto, `POST /auth/register` responde 409 `STALE_LEGAL_DOCUMENT` (correcto: no hay documentos reales).

## 3. Arrancar el backend

```powershell
$env:ETICADEV_DB_URL='jdbc:postgresql://localhost:5432/eticadev'
$env:ETICADEV_DB_USER='eticadev'
$env:ETICADEV_DB_PASSWORD='eticadev'
$env:SPRING_PROFILES_ACTIVE='local'

& 'C:\Program Files\JetBrains\IntelliJ IDEA 2025.1.1.1\plugins\maven\lib\maven3\bin\mvn.cmd' spring-boot:run
```

Espera a ver `Started EticaDevApplication`. Verifica: `GET http://localhost:8080/actuator/health` → `UP`.

Flyway aplica V1–V8 al arrancar: 22 tablas, 16 lecciones, 48 pantallas, 10 insignias.

## 4. Importar en Postman

1. **Import → File** → `postman/EticaDev.postman_collection.json`.
2. **Import → File** → `postman/EticaDev.postman_environment.json`.
3. Selecciona el entorno **ÉticaDev Local** (arriba a la derecha).

## 5. Ejecutar en este orden

1. `00 - Setup`: registra usuario, captura `demoEmail`, tokens, `levelId` y `lessonId1..4`.
2. `01 - Cuenta y documentos legales`.
3. `02 - Contenido y progreso`.
4. `03 - Evaluaciones`: aprueba 4 lecciones (4/5), luego el desafío (6/8). Necesario para desbloquear el reto.
5. `04 - Juegos y gamificación`: inicia partida, envía 5 acciones, abandona otra, consulta energía/XP/insignias.
6. `05 - Privacidad y ARCO`.
7. `06 - Errores esperados`: 400/401/404/409 (esos tests verifican código explícito, no 2xx).
8. `99 - Limpieza`: solicitud de eliminación, cambio de contraseña y logout (**al final**, porque revoca sesiones).

Los scripts `test` guardan automáticamente `accessToken`, `refreshToken`, `assessmentToken`, `attemptId`, `gameSessionId` y `arcoRequestId` en el entorno. Las claves de idempotencia usan `{{$guid}}`, salvo dos peticiones con clave fija para demostrar el 409.

## Notas

- Los correos son aleatorios (`{{$guid}}`); no necesitas limpiar usuarios entre ejecuciones.
- La victoria de repaso entrega +20 XP solo la primera vez; la segunda partida del collection dará 0 XP por diseño.
- `POST /users/me/deletion-request` registra la solicitud pero **no restringe la cuenta ni borra datos** (requiere resolución legal real).
- Los textos legales sembrados son de prueba, **no documentos legales válidos**.
- Para generación real hace falta el módulo `ai/` del Integrante 2 y `GROQ_API_KEY`; hasta entonces el perfil `local` usa el simulador y `prod` devuelve 503 controlado.
