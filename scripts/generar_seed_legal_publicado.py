"""Genera un SQL de publicacion legal SIN inventar datos ni aprobaciones.

Uso:
    python scripts/generar_seed_legal_publicado.py <archivo_privado.json> <salida.sql>

El archivo privado NO debe versionarse. Formato esperado:

{
  "revision_aprobada": true,
  "responsable": "...",
  "domicilio": "...",
  "correo_arco": "...",
  "proveedores": "...",
  "fecha_publicacion": "2026-12-01T00:00:00Z",
  "documentos": {
    "terminos": {
      "version": "1.0.0",
      "contenido_markdown": "...",
      "hash_declarado": "opcional"
    },
    "privacidad": {
      "version": "1.0.0",
      "contenido_markdown": "...",
      "hash_declarado": "opcional"
    }
  }
}

El script NO imprime valores sensibles: solo los nombres de las variables que
deben configurarse manualmente en Railway.
"""
import hashlib
import json
import re
import sys
from pathlib import Path


def sha256(texto: str) -> str:
    return hashlib.sha256(texto.encode("utf-8")).hexdigest()


def literal_sql(texto: str) -> str:
    """Literal E'...' con \\n explicito, seguro ante CRLF de Windows."""
    escapado = texto.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace("'", "''")
    return "E'" + escapado + "'"


def validar(datos: dict) -> None:
    if datos.get("revision_aprobada") is not True:
        raise SystemExit("RECHAZADO: revision_aprobada debe ser true y debe provenir de una aprobacion real.")
    for clave in ("responsable", "domicilio", "correo_arco", "proveedores", "fecha_publicacion"):
        if not str(datos.get(clave, "")).strip():
            raise SystemExit(f"RECHAZADO: falta {clave}.")

    documentos = datos.get("documentos", {})
    for tipo in ("terminos", "privacidad"):
        doc = documentos.get(tipo)
        if not doc:
            raise SystemExit(f"RECHAZADO: falta el documento {tipo}.")
        version = str(doc.get("version", "")).strip()
        contenido = str(doc.get("contenido_markdown", ""))
        if not version or not contenido.strip():
            raise SystemExit(f"RECHAZADO: version o contenido vacio en {tipo}.")
        if "-demo" in version.lower() or "-draft" in version.lower() or "borrador" in version.lower():
            raise SystemExit(f"RECHAZADO: la version de {tipo} no puede ser demo/borrador.")
        if re.search(r"\[\[.*?\]\]", contenido, re.DOTALL):
            raise SystemExit(f"RECHAZADO: quedan marcadores [[...]] en {tipo}.")
        declarado = str(doc.get("hash_declarado", "")).strip()
        if declarado and declarado.lower() != sha256(contenido):
            raise SystemExit(f"RECHAZADO: el hash declarado de {tipo} no coincide con el contenido.")


def main() -> None:
    if len(sys.argv) != 3:
        raise SystemExit("Uso: python generar_seed_legal_publicado.py <archivo_privado.json> <salida.sql>")
    datos = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    validar(datos)

    filas = []
    for tipo in ("terminos", "privacidad"):
        doc = datos["documentos"][tipo]
        contenido = doc["contenido_markdown"]
        filas.append(
            "    (gen_random_uuid(), '{tipo}', '{version}', {contenido}, '{hash}', '{fecha}', true)".format(
                tipo=tipo,
                version=doc["version"],
                contenido=literal_sql(contenido),
                hash=sha256(contenido),
                fecha=datos["fecha_publicacion"],
            )
        )

    sql = "\n".join([
        "-- Documentos legales PUBLICADOS. Generado con datos reales autorizados.",
        "-- NO ejecutar hasta que la aprobacion juridica y las variables de Railway esten listas.",
        "INSERT INTO versiones_documentos_legales",
        "    (id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo)",
        "VALUES",
        ",\n".join(filas),
        "ON CONFLICT (tipo_documento, version_documento) DO UPDATE SET",
        "    contenido = EXCLUDED.contenido,",
        "    hash_contenido = EXCLUDED.hash_contenido,",
        "    fecha_publicacion = EXCLUDED.fecha_publicacion,",
        "    activo = EXCLUDED.activo;",
        "",
    ])
    salida = Path(sys.argv[2])
    salida.write_text(sql, encoding="utf-8")
    print(f"Generado {salida} con 2 documentos PUBLICADOS (hashes verificados).")
    print("Variables a configurar manualmente en Railway (valores NO impresos):")
    for nombre in (
        "ETICADEV_LEGAL_RESPONSABLE",
        "ETICADEV_LEGAL_DOMICILIO",
        "ETICADEV_LEGAL_ARCO_EMAIL",
        "ETICADEV_LEGAL_PROVEEDORES",
        "ETICADEV_LEGAL_REVISION_APROBADA=true",
    ):
        print("  - " + nombre)


if __name__ == "__main__":
    main()
