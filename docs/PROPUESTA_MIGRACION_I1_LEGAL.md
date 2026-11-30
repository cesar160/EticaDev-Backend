# Propuesta de migración para Integrante 1 — documentos legales

**NO APLICADA.** Integrante 3 no modifica `src/main/resources/db/migration/` ni `docs/db/`.
Esta propuesta es para coordinación con el dueño de las migraciones.

## Problema

- `documentos_legales_plantilla.json` define `fecha_publicacion: null` y `activo: false` para los
  borradores v1.0, pero la migración `V1__cuentas_documentos_sesiones.sql` declara
  `fecha_publicacion timestamptz NOT NULL`.
- Las guardas `validar_version_documental` de `V6__restricciones_indices.sql` exigen `activo=true`
  para insertar en `aceptaciones_legales` y `registros_privacidad`. Por eso la semilla de demo
  usa `activo=true` y una fecha de texto: **no es una aprobación**, solo una limitación técnica.
- No hay columna para `estado_editorial` ni `aprobado_por`, presentes en el paquete legal.

## Cambio propuesto (migración nueva V9, a cargo de I1)

```sql
-- Propuesta únicamente; NO ejecutar desde el módulo del Integrante 3.
ALTER TABLE versiones_documentos_legales
    ALTER COLUMN fecha_publicacion DROP NOT NULL;

ALTER TABLE versiones_documentos_legales
    ADD COLUMN estado_documento varchar(20) NOT NULL DEFAULT 'BORRADOR',
    ADD CONSTRAINT chk_estado_documento_legal
        CHECK (estado_documento IN ('BORRADOR', 'DEMO', 'PUBLICADO'));

COMMENT ON COLUMN versiones_documentos_legales.fecha_publicacion IS
    'NULL mientras el documento no esté publicado; no equivale a aprobación jurídica.';
COMMENT ON COLUMN versiones_documentos_legales.estado_documento IS
    'BORRADOR/DEMO/PUBLICADO. Independiente de activo, que es un estado técnico de vigencia.';
```

## Impacto en el backend (ya preparado)

- `LegalVersionEntity.fechaPublicacion` ya es `nullable=true`; `LegalService` ya serializa
  `publishedAt=null` cuando la columna esté vacía. No requiere otro cambio.
- `LegalDocumentStatus` ya modela `BORRADOR`, `DEMO` y `PUBLICADO`. Cuando exista la columna,
  `LegalDocumentIntegrity.estado()` puede pasar a leerla como fuente oficial, manteniendo la
  detección por sufijo/marcadores como compatibilidad.
- La semilla demo dejará de necesitar la fecha artificial y podrá usar `fecha_publicacion=NULL`.

## Guardas

Si se añade `estado_documento`, conviene que `validar_version_documental` siga exigiendo
`activo=true`, y que la aprobación en producción se rija por `estado_documento='PUBLICADO'`
más la configuración de aprobación de `LegalPublicationConfig` (responsable, domicilio,
correo ARCO, proveedores y revisión legal).
