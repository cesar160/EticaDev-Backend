-- Semilla solo para pruebas manuales con Postman en local.
-- Los textos son de demostracion: NO son documentos legales reales.
INSERT INTO versiones_documentos_legales
    (id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo)
VALUES
    ('00000000-0000-4000-8000-000000000080', 'terminos', 'v1-demo',
     'Terminos de demostracion para pruebas locales.', repeat('0', 64), now(), true),
    ('00000000-0000-4000-8000-000000000090', 'privacidad', 'v1-demo',
     'Aviso de privacidad de demostracion para pruebas locales.', repeat('0', 64), now(), true)
ON CONFLICT (id) DO NOTHING;
