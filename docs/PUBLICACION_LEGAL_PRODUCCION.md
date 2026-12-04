# Publicación legal en producción (procedimiento seguro)

Estado actual: **BLOQUEADA**. El paquete `EticaDev_Paquete_Legal_Revision_v3.zip` es un dossier
de revisión, no un paquete publicable: aún faltan nombre legal, domicilio, proveedores verificados
y revisión jurídica. No marcar `ETICADEV_LEGAL_REVISION_APROBADA=true` hasta que exista aprobación real.

## 1. Datos privados (en el panel autorizado, nunca en el repo ni en chats)

En Railway → `natural-creativity` → `production` → servicio `EticaDev-Backend` → **Variables**:

```
ETICADEV_LEGAL_RESPONSABLE=<nombre legal real>
ETICADEV_LEGAL_DOMICILIO=<domicilio real autorizado>
ETICADEV_LEGAL_ARCO_EMAIL=<correo ARCO verificado>
ETICADEV_LEGAL_PROVEEDORES=<valor verificado aceptado por el backend>
ETICADEV_LEGAL_REVISION_APROBADA=true   <- solo tras aprobación real
```

No definir `ETICADEV_ALLOW_DEMO` ni `ETICADEV_ALLOW_DRAFTS` en producción: el backend falla al arrancar.

## 2. Textos finales y SQL

1. Tomar los borradores de `01_DOCUMENTOS/` del paquete v3 y sustituir **todos** los marcadores
   `[[...]]` por datos reales. Congelar los textos tras la revisión jurídica.
2. Crear localmente un archivo **no versionado** (ya ignorado por `.gitignore`), por ejemplo
   `legal_publicacion_privado.json`, con este formato:

```json
{
  "revision_aprobada": true,
  "responsable": "...",
  "domicilio": "...",
  "correo_arco": "...",
  "proveedores": "...",
  "fecha_publicacion": "2026-12-01T00:00:00Z",
  "documentos": {
    "terminos": { "version": "1.0.0", "contenido_markdown": "...", "hash_declarado": "opcional" },
    "privacidad": { "version": "1.0.0", "contenido_markdown": "...", "hash_declarado": "opcional" }
  }
}
```

3. Generar el SQL (el script valida que no queden marcadores, que la versión no sea demo/borrador
   y que los hashes coincidan; **no imprime los valores sensibles**):

```powershell
python scripts\generar_seed_legal_publicado.py legal_publicacion_privado.json scripts\seed-legal-publicado.sql
```

4. Aplicar el SQL en el PostgreSQL de Railway con `psql -f` desde el archivo générico
   (no pegar desde PowerShell: rompe UTF-8 y el hash deja de coincidir).

## 3. Verificación

```text
GET /api/v1/legal/documents/current?type=TERMS  -> 200, "estado":"PUBLICADO", sin avisoAcademico
GET /api/v1/legal/documents/current?type=PRIVACY_NOTICE -> 200
POST /api/v1/auth/register -> 201
```

Hasta que esos pasos se completen con datos reales, el frontend seguirá mostrando correctamente
el error `503 LEGAL_NOT_PUBLISHED` y el registro permanecerá bloqueado.
