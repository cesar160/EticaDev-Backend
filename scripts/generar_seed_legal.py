"""Genera scripts/seed-legal-demo.sql con los documentos DEMO para la demostración académica.

Uso (desde cualquier directorio):
    python generar_seed_legal.py

Fuente única de verdad: scripts/fuentes/documentos_legales_plantilla_demo.json (textos DEMO
completos, sin marcadores). El generador verifica el hash declarado del texto, añade un aviso
académico visible y calcula un NUEVO hash para el documento DEMO resultante. Solo se sirve con
eticadev.legal.allow-demo=true (perfiles 'local'/'academic-demo'). NO usar en producción.
"""
import hashlib
import json
import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
# Fuente DEMO controlada y versionada: el generador funciona desde un clon limpio.
# Contiene los textos DEMO completos, SIN marcadores [[...]] y sin datos reales; nunca se publica como PUBLICADO.
FUENTE = RAIZ / "scripts" / "fuentes" / "documentos_legales_plantilla_demo.json"
SALIDA = RAIZ / "scripts" / "seed-legal-demo.sql"
IDS = {"terminos": "00000000-0000-4000-8000-000000000080",
       "privacidad": "00000000-0000-4000-8000-000000000090"}
VERSION_DEMO = "1.0.0-demo"
# Debe coincidir con LegalPublicationConfig.AVISO_DEMO en el backend.
AVISO_DEMO = (
    "DOCUMENTO DE DEMOSTRACIÓN ACADÉMICA. Ejemplo para la clase de Ética y Legislación "
    "en Tecnologías de la Información. NO está aprobado para publicación, NO constituye "
    "un aviso de privacidad ni términos vigentes. Se usa solo con cuentas y datos ficticios."
)
# La columna fecha_publicacion es NOT NULL en la migracion V1 de I1. Esta fecha es la del
# texto de trabajo (29/11/2026), NO una autorizacion de publicacion. Se propone a I1 una
# migracion que permita NULL; mientras tanto, activo=true es solo una necesidad tecnica
# de las guardas de V6 para poder registrar aceptaciones/privacidad en pruebas locales.
FECHA_DEMO = "2026-11-29T00:00:00Z"


def sha256(texto: str) -> str:
    return hashlib.sha256(texto.encode("utf-8")).hexdigest()


def literal_sql(texto: str) -> str:
    """Literal E'...' con \\n explicito: inmune a la conversion CRLF de Git en Windows."""
    escapado = texto.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace("'", "''")
    return "E'" + escapado + "'"


def main() -> None:
    paquete = json.loads(FUENTE.read_text(encoding="utf-8"))
    lineas = [
        "-- Semilla SOLO para demostracion academica en local.",
        "-- Generada desde scripts/fuentes/documentos_legales_plantilla_demo.json (textos DEMO completos).",
        "-- Version 1.0.0-demo: aviso academico visible + texto DEMO completo SIN marcadores [[...]].",
        "-- NO son documentos publicados ni aprobados; NO usar en produccion.",
        "-- El backend solo los sirve con eticadev.legal.allow-demo=true (perfil 'local').",
        "-- activo=true y fecha_publicacion son necesarios por las migraciones V1/V6 de I1;",
        "-- NO implican aprobacion juridica. Ver docs/INTEGRACION_LEGAL_I3.md.",
        "",
        "INSERT INTO versiones_documentos_legales",
        "    (id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo)",
        "VALUES",
    ]

    filas = []
    for doc in paquete["documentos"]:
        tipo = doc["tipo_documento"]
        original = doc["contenido_markdown"]
        declarado = doc["hash_contenido_sha256_propuesto"]
        if sha256(original) != declarado.lower():
            raise SystemExit(f"Hash declarado no coincide para {tipo}: {declarado} != {sha256(original)}")
        if re.search(r"\[\[.*?\]\]", original, re.DOTALL):
            raise SystemExit(f"El texto DEMO de {tipo} no debe contener marcadores [[...]]")

        contenido = f"> **{AVISO_DEMO}**\n\n{original}"
        filas.append(
            "    ('{id}', '{tipo}', '{version}', {contenido}, '{hash}', '{fecha}', true)".format(
                id=IDS[tipo], tipo=tipo, version=VERSION_DEMO,
                contenido=literal_sql(contenido), hash=sha256(contenido), fecha=FECHA_DEMO))

    lineas.append(",\n".join(filas) + "\nON CONFLICT (id) DO UPDATE SET "
                  "tipo_documento = EXCLUDED.tipo_documento, "
                  "version_documento = EXCLUDED.version_documento, "
                  "contenido = EXCLUDED.contenido, "
                  "hash_contenido = EXCLUDED.hash_contenido, "
                  "fecha_publicacion = EXCLUDED.fecha_publicacion, "
                  "activo = EXCLUDED.activo;")
    SALIDA.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"Generado {SALIDA} con {len(filas)} documentos DEMO (aviso visible, hashes verificados).")


if __name__ == "__main__":
    main()
