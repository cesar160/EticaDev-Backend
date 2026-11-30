# Integración del paquete legal v1.0 — Integrante 3 (Spring Boot)

**Estado:** borradores integrados **solo para desarrollo**. NO autorizado para publicación.
**Fecha:** 29/11/2026. **Origen:** `EticaDev/00_LEER_PRIMERO.md`, `06_CONTRATO_BACKEND.md`,
`08_PROMPT_PARA_IA_BACKEND.md` y `documentos_legales_plantilla.json`.

## Qué se integró

| Elemento | Implementación |
|---|---|
| Textos reales (términos y aviso) | `postman/seed-postman.sql`, generado desde el JSON por `postman/generar_seed_legal.py`. Hash SHA-256 declarado = hash calculado. |
| Estado borrador | Versión `1.0.0-draft`, marcadores `[[...]]` conservados sin modificar. |
| Publicación/lectura | `LegalService` sirve solo versiones sin marcadores y sin sufijo `-draft`, salvo `eticadev.legal.allow-drafts=true` (único en perfil `local`). |
| Historial | `GET /api/v1/legal/documents/{id}` sigue devolviendo versiones históricas publicadas; los borradores quedan ocultos por defecto. |
| Aceptación en registro | `AuthService` rechaza documentos borrador salvo el mismo flag de desarrollo. Quedan registrados `documento_version_id` y `metodo_aceptacion`. |
| Verificación de integridad | `LegalDocumentIntegrity`: detecta marcadores y comprueba SHA-256 (contrato 06, reglas 6 y 20). |
| Configuración | `eticadev.legal.allow-drafts` (default `false`, override por `ETICADEV_ALLOW_DRAFTS`). `application-local.yml` lo activa; `prod` no lo hereda. |
| Pruebas | `LegalDocumentIntegrityTest`, `LegalDraftIntegrationTest`, y caso nuevo en `LegalIntegrationTest`. |

## Diferencias encontradas (no corregidas: no son competencia de I3)

1. **`fecha_publicacion` `NOT NULL` en V1** frente a `fecha_publicacion: null` del JSON.
   No se puede sembrar un borrador con fecha nula ni detectar borrador por esa columna.
   Se usa el sufijo `-draft` y/o los marcadores como marcador de borrador.
2. **Guardas de V6** (`validar_version_documental`) exigen `activo=true` para insertar en
   `aceptaciones_legales` y `registros_privacidad`. Un borrador con `activo=false` no permite
   registrar usuarios. La semilla local usa `activo=true` **solo para poder probar**; no es aprobación.
3. **Sin columna de estado editorial** (`estado_editorial`, `aprobado_por` del JSON) en
   `versiones_documentos_legales`. No se persisten.
4. **Canal ARCO `NO_CONFIGURADO`** (`correo`, `nombre_responsable`, `domicilio_responsable` a null).
   No se inventa ningún dato; el flujo ARCO no se declara listo para producción.
5. **Plazos**: `ETICADEV_ARCO_RESPONSE_DAYS=0` sigue siendo un valor técnico, no un plazo legal.
   El documento de procedimiento menciona 20/15 días, pero `09_REFERENCIAS_NORMATIVAS.md` pide
   confirmar numeración y reforma vigente antes de aprobar. No se cambia el default.
6. **Aviso simplificado** (archivo 02): el contrato de API solo contempla `TERMS` y
   `PRIVACY_NOTICE`. Mostrarlo es responsabilidad de Web/Android desde la API, no duplicarlo en backend.

## Propuesta al Integrante 1 (coordinar, NO implementado aquí)

- Permitir `fecha_publicacion` nullable o añadir `estado_documento` (`DRAFT`/`PUBLISHED`) a
  `versiones_documentos_legales` en una migración nueva.
- Ajustar `validar_version_documental` para aceptar borradores en desarrollo con control explícito.
- Valorar columnas `aprobado_por` / `estado_editorial` si se requiere auditoría editorial.
- Ninguna de estas ampliaciones se aplicó: las migraciones V1–V8 siguen intactas.

## Bloqueos para producción

- Sustituir `[[...]]` por datos reales verificados (responsable, domicilio, correo ARCO, soporte,
  proveedores, regiones, conservación) — ver `05_DATOS_REALES_PARA_PUBLICAR.md`.
- Obtener autorización y revisión jurídica; fijar fecha real de publicación.
- Semilla de I1 con documentos aprobados (sin marcadores, hash verificado), `activo=true`.
- Canal ARCO operativo y controlado. Sin esto, el flujo se considera **solo de desarrollo**.

## Verificación local

```powershell
python postman\generar_seed_legal.py
Get-Content postman\seed-postman.sql | docker exec -i eticadev-postman psql -U eticadev -d eticadev
# backend con SPRING_PROFILES_ACTIVE=local
GET http://localhost:8080/api/v1/legal/documents/current?type=TERMS
```
