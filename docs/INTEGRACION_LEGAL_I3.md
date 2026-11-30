# Integración legal en modo demostración — Integrante 3

**Estado:** modo DEMO académico, **no publicado ni aprobado jurídicamente**.
**Fecha:** 29/11/2026. Responde al paquete legal v1.0 y a la decisión del equipo de seguir
desarrollando Spring Boot sin abrir registros públicos reales.

## Tres estados de documento

| Estado | Cómo se reconoce | Dónde se sirve | Aviso visible |
|---|---|---|---|
| `BORRADOR` | versión `-draft` o marcadores `[[...]]` | Solo con `allow-drafts=true` (nunca en local por defecto) | `AVISO_BORRADOR` |
| `DEMO` | versión `-demo` (conserva marcadores ilustrativos) | Solo con `allow-demo=true` (perfil `local`) | `AVISO_DEMO` en `content` y en `avisoAcademico` |
| `PUBLICADO` | sin marcadores, versión normal | Todos los entornos; en `prod` exige aprobación completa | ninguno |

`LegalDocumentIntegrity.estado()` clasifica; `LegalService` y `AuthService` fuerzan el flag
correspondiente. `LegalDocumentResponse` expone `estado` y `avisoAcademico` para que Web y
Android muestren el carácter académico sin duplicar textos.

## Decisiones aplicadas

1. **`activo=true` NO es aprobación jurídica.** Es solo un estado técnico exigido por la BD.
   La aprobación se acredita con configuración real por entorno.
2. **Demo exclusivamente en desarrollo.** `application-local.yml` activa `allow-demo=true`;
   `prod` y `test` lo dejan en `false`. Si se intenta activar demo/borrador en `prod`, la
   aplicación falla al arrancar con un mensaje explícito.
3. **Bloqueo en producción.** Si faltan responsable, domicilio, correo ARCO, proveedores o
   revisión legal, `LegalPublicationConfig.publicacionHabilitada()` es `false`:
   `/legal/documents/*` responde `503 LEGAL_NOT_PUBLISHED` y `/auth/register` también.
   Los logs solo nombran los campos ausentes, nunca valores.
4. **Cuentas ficticias.** En modo demo, `DemoAccountPolicy` solo acepta correos de dominios
   ficticios configurables (`@ejemplo.com`, `@example.com`, `@ficticio.com`, `@demo.local`,
   `@test.local` por defecto; ampliable con `ETICADEV_DEMO_EMAIL_DOMAINS`).
5. **Plazos ARCO intactos.** `ETICADEV_ARCO_RESPONSE_DAYS` sigue siendo un valor técnico; no
   se presenta como plazo legal. El flujo se prueba solo con cuentas ficticias.
6. **Sin duplicación de textos.** La semilla se genera desde `documentos_legales_plantilla.json`;
   Web/Android consumen la API como única fuente de verdad.

## Cómo ejecutar la demostración

```powershell
python postman\generar_seed_legal.py
docker cp postman\seed-postman.sql eticadev-postman:/tmp/seed-postman.sql
docker exec eticadev-postman psql -U eticadev -d eticadev -f /tmp/seed-postman.sql
# backend: SPRING_PROFILES_ACTIVE=local (allow-demo=true, allow-drafts=false)
GET http://localhost:8080/api/v1/legal/documents/current?type=TERMS
```
No usar `Get-Content | psql` en PowerShell 5.1: rompe la codificación UTF-8 y el hash SHA-256.

Respuesta esperada: `version=1.0.0-demo`, `estado=DEMO`, `avisoAcademico` con el texto de
demostración y `content` con el mismo aviso al inicio. `POST /auth/register` funciona con
`...@ejemplo.com` y es rechazado con cualquier otro dominio.

## Coordinación pendiente con Integrante 1

Ver `PROPUESTA_MIGRACION_I1_LEGAL.md`. Resumen: `fecha_publicacion` es `NOT NULL` en V1 mientras
el JSON de borradores la define `null`, y las guardas de V6 exigen `activo=true` para registrar
aceptaciones. **No se aplicó ninguna migración**: el entidad ya está preparada (`nullable=true`)
para cuando I1 publique el cambio. Hoy la semilla demo usa una fecha de texto como valor técnico.

## Diferencias documentadas (sin corregir)

- `estado_editorial` / `aprobado_por` del JSON no tienen columna en la BD.
- Canal ARCO `NO_CONFIGURADO`: no se inventan correos ni responsables.
- Aviso simplificado (archivo 02) es responsabilidad de UI, no del contrato de API.
- Los textos de ejemplo conservan marcadores `[[...]]` a propósito, con aviso visible.

## Bloqueos para publicación real

Sustituir marcadores por datos verificados, obtener autorización y revisión jurídica, configurar
las cinco variables de aprobación en producción y sembrar versiones `PUBLICADO` con hash real.
Hasta entonces, el sistema **no afirma cumplimiento legal**.
