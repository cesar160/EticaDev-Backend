# Entrega — demo académica ÉticaDev (corte 01/12/2026)

**Ramas de trabajo:** `feature/demo-academica-p0` (backend y frontend). Sin merge a `main`.
**Estado de publicación real:** BLOQUEADA. No se tocaron variables ni datos de Railway `production`.

## Matriz de auditoría (resumen)

| Ítem | Clasificación | Evidencia |
|---|---|---|
| V1–V8, `suprimir_cuenta_usuario(uuid)` en V6, `fecha_publicacion NOT NULL` | YA EXISTE / FUNCIONA Y PROBADO | `V6:285-316`, `V1:31`, `MigracionesV6Test`, `SupresionCuentaTest` |
| `deletion-request` 202 `RECEIVED` + idempotencia, sin borrado | FUNCIONA Y PROBADO | `ArcoController:58-65`, `ArcoService:76-100`, `PrivacyIntegrationTest:113-153` |
| Supresión efectiva orquestada desde API | FALTA / FUERA DEL ALCANCE | Ningún servicio Java invoca la función SQL |
| Login/refresh rechazan cuenta restringida | FUNCIONA Y PROBADO | `AuthService:127-130,158-162`, `AuthIntegrationTest:213-223` |
| Revocación por refresh reutilizado y cambio de password | FUNCIONA Y PROBADO | `AuthSessionRevoker:25-32`, `UserService:68-72` |
| JWT vigente tras revocar refresh / restringir cuenta | FALLA (ventana residual de 15 min) | `JwtConfig:51-64`, `SecurityConfig:37`, `TokenService:34-46`; se añadió test de caracterización DEL-08 |
| Bloqueo 503 en prod y flags demo/draft | FUNCIONA Y PROBADO | `LegalService:66-72`, `LegalPublicationConfig:67-97` |
| Demo local (correos ficticios + documentos `1.0.0-demo`) | FUNCIONA Y PROBADO | `application-local.yml:5-8`, `DemoAccountPolicy:34-46`, `LegalDemoIntegrationTest` |
| `generar_seed_legal.py` desde clon limpio | FALLA → CORREGIDO | Antes leía un JSON fuera del repo; ahora usa `scripts/fuentes/documentos_legales_plantilla_demo.json` |
| Módulo `ai`/Groq y cliente HTTP | YA EXISTE / FUNCIONA Y PROBADO | `origin/main` `cc4ba83`: `GroqClient`, `PromptFactory`, `GroqActivityGenerator`, `GeneratedActivityValidator`; tests `GroqClientTest`, `GroqActivityGeneratorTest`, `GeneratedActivityValidatorTest` |
| Payload al proveedor sin PII | FUNCIONA Y PROBADO | `PromptFactory.buildUserMessage` solo fragmentos educativos; `GroqClientTest.cuerpoEnviadoAGroqNoContieneDatosPersonales` (nuevo) y `VariantIntegrationTest` reforzado |
| Publicación legal real | FUERA DEL ALCANCE / BLOQUEADO | Faltan identidad, domicilio, revisión jurídica y 5 variables |

## Cambios exactos

Backend (`EticaDev-Backend`, rama `feature/demo-academica-p0`):
- `scripts/generar_seed_legal.py`: fuente DEMO versionada dentro del repo.
- `scripts/fuentes/documentos_legales_plantilla_demo.json` (nuevo): plantilla sintética con marcadores `[[...]]`, sin datos reales.
- `src/test/java/com/eticadev/legal/DemoSeedIntegrityTest.java` (nuevo): GEN-01/LEG-02, hashes y aviso DEMO.
- `src/test/java/com/eticadev/auth/AuthIntegrationTest.java`: test DEL-08 de caracterización del JWT residual.
- `src/test/java/com/eticadev/activities/VariantIntegrationTest.java`: validación de claves del payload GROQ-01 a nivel de puerto.
- `src/test/java/com/eticadev/ai/GroqClientTest.java`: test GROQ-01 sobre el cuerpo HTTP enviado a Groq con servidor simulado.
- La rama fue rebaseada sobre `origin/main` (`cc4ba83`, integración de Groq).
- `.gitignore`: ignora JSON privado y SQL de publicación.
- `docs/PUBLICACION_LEGAL_PRODUCCION.md`, `scripts/generar_seed_legal_publicado.py`: preparación segura para futura publicación (no ejecutada).

Frontend (`EticaDev-Frontend`, rama `feature/demo-academica-p0`):
- `src/screens/profile/DeleteAccountScreen.tsx`: etiqueta **“Solicitar eliminación”**, acuse con **folio/estado** y aviso explícito de que la cuenta sigue activa.

Sin cambios en migraciones Flyway aplicadas. Sin endpoints nuevos. Sin contacto con Railway de producción.

## Pruebas ejecutadas

- Línea base (antes de cambios): `mvn -B test` en Maven 3.9 / Java 21.0.12.1 / Testcontainers postgres:16 → **98 tests, 0 fallos, 0 errores, BUILD SUCCESS**.
- Ejecución final (sobre `origin/main` `cc4ba83` + rama de trabajo, con Groq incluido): **117 tests, 0 fallos, 0 errores, 0 omitidos, BUILD SUCCESS** (Java 21.0.12.1, Maven 3.9.9, Testcontainers postgres:16). Incluye `DemoSeedIntegrityTest`, `AuthIntegrationTest.accessJwtEmitidoSigueVigenteHastaExpirarTrasRestringirLaCuenta`, `VariantIntegrationTest` reforzado y `GroqClientTest.cuerpoEnviadoAGroqNoContieneDatosPersonales`.
- Frontend: `npm run typecheck` → sin errores.

Comando reproducible (desde la raíz del backend, con Docker Desktop activo):

```powershell
docker run --rm `
  -v "C:\Users\ctole\Downloads\EticaDev\EticaDev-Backend:/workspace" `
  -v "//var/run/docker.sock:/var/run/docker.sock" `
  -v eticadev-m2:/root/.m2 -w /workspace `
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal `
  maven:3.9-eclipse-temurin-21 mvn -B test
```

## Guía reproducible para la presentación

1. Backend en perfil `local` (nunca expuesto públicamente): `SPRING_PROFILES_ACTIVE=local` con PostgreSQL aislado.
2. Sembrar demo: `python scripts\generar_seed_legal.py` y aplicar `scripts\seed-legal-demo.sql`.
3. Verificar documentos: `GET /api/v1/legal/documents/current?type=TERMS` y `?type=PRIVACY_NOTICE` → `1.0.0-demo`, `estado=DEMO`, aviso académico visible.
4. Registro con correo ficticio (`@ejemplo.com`), login, niveles/lecciones, quiz, perfil y **Solicitar eliminación** → `202 RECEIVED` con folio.
5. Decir exactamente: la solicitud se registra; el borrado efectivo está en la BD pero no hay orquestación desde API.
6. Al cerrar: apagar servicios, depurar cuentas sintéticas y dejar caducar respaldos cifrados (máx. 2 copias / 14 días). No hay endpoints `/backup` ni `/restore`.

## Bloqueadores para uso real

- Identidad legal, domicilio, proveedores verificados y revisión jurídica pendientes; no se puede activar `ETICADEV_LEGAL_REVISION_APROBADA`.
- Groq sí está integrado en `origin/main`, pero requiere `GROQ_API_KEY` válida; sin ella las generaciones responden error controlado. No se probó contra la API real, solo con cliente simulado.
- Ventana residual del access JWT (15 min) tras revocación; documentada con test DEL-08.
- Respaldo/restauración periódica y auditoría de seguridad: fuera del alcance de la demo.
