"""Genera postman/seed-postman.sql a partir del paquete legal v1.0 (unica fuente de verdad).

Uso (desde cualquier directorio):
    python generar_seed_legal.py

El JSON de entrada vive en la carpeta padre del repositorio backend. Los textos se
insertan como BORRADORES: conservan sus marcadores [[...]] y su version 1.0.0-draft,
con hash SHA-256 verificado. Solo se pueden servir con eticadev.legal.allow-drafts=true
(perfil 'local'). NO usar esta semilla en produccion.
"""
import hashlib
import json
import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
FUENTE = RAIZ.parent / "documentos_legales_plantilla.json"
SALIDA = RAIZ / "postman" / "seed-postman.sql"
IDS = {"terminos": "00000000-0000-4000-8000-000000000080",
       "privacidad": "00000000-0000-4000-8000-000000000090"}
# La columna fecha_publicacion es NOT NULL en la migracion V1. Esta fecha es la del
# texto de trabajo (29/11/2026), NO una autorizacion de publicacion: activo=false
# seria lo esperado en produccion, pero las guardas de V6 exigen activo=true para
# poder registrar aceptaciones/privacidad en las pruebas locales.
FECHA_BORRADOR = "2026-11-29T00:00:00Z"


def main() -> None:
    paquete = json.loads(FUENTE.read_text(encoding="utf-8"))

    lineas = [
        "-- Semilla SOLO para pruebas manuales con Postman en local.",
        "-- Generada desde documentos_legales_plantilla.json (paquete legal v1.0).",
        "-- Los textos son BORRADORES: contienen marcadores [[...]] y su version es 1.0.0-draft.",
        "-- NO son documentos publicados. NO usar en produccion.",
        "-- El backend solo los sirve con eticadev.legal.allow-drafts=true (perfil 'local').",
        "-- activo=true es necesario por las guardas de la migracion V6; NO implica aprobacion.",
        "-- Nota de integridad: activo y fecha_publicacion no pueden reflejar 'publicacion aprobada'",
        "-- porque la bd de I1 no tiene columna de estado editorial. Propuesto a I1.",
        "",
        "INSERT INTO versiones_documentos_legales",
        "    (id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo)",
        "VALUES",
    ]

    filas = []
    for doc in paquete["documentos"]:
        tipo = doc["tipo_documento"]
        contenido = doc["contenido_markdown"]
        hash_real = hashlib.sha256(contenido.encode("utf-8")).hexdigest()
        declarado = doc["hash_contenido_sha256_propuesto"]
        if hash_real != declarado.lower():
            raise SystemExit(f"Hash declarado no coincide para {tipo}: {declarado} != {hash_real}")
        if not re.search(r"\[\[.*?\]\]", contenido, re.DOTALL):
            raise SystemExit(f"Se esperaban marcadores [[...]] en el borrador de {tipo}")
        escaped = contenido.replace("'", "''")
        filas.append(
            "    ('{id}', '{tipo}', '{version}', '{contenido}', '{hash}', '{fecha}', true)".format(
                id=IDS[tipo], tipo=tipo, version=doc["version_documento"],
                contenido=escaped, hash=hash_real, fecha=FECHA_BORRADOR))

    lineas.append(",\n".join(filas) + "\nON CONFLICT (id) DO UPDATE SET "
                  "tipo_documento = EXCLUDED.tipo_documento, "
                  "version_documento = EXCLUDED.version_documento, "
                  "contenido = EXCLUDED.contenido, "
                  "hash_contenido = EXCLUDED.hash_contenido, "
                  "fecha_publicacion = EXCLUDED.fecha_publicacion, "
                  "activo = EXCLUDED.activo;")
    SALIDA.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"Generado {SALIDA} con {len(filas)} documentos borrador (hashes verificados).")


if __name__ == "__main__":
    main()
