-- ÉticaDev — V2: catálogo educativo y contenido versionado.
-- La FK compuesta de lecciones.version_vigente_id se añade en V6, después de
-- crear ambas tablas y el UNIQUE(leccion_id, id) de versiones_leccion.
-- NO se siembran aquí textos de lecciones: son insumos externos no aprobados.

CREATE TABLE niveles (
    id                uuid         PRIMARY KEY,
    orden             integer      NOT NULL,
    titulo            varchar(100) NOT NULL,
    descripcion       text,
    fecha_publicacion timestamptz,
    activo            boolean      NOT NULL DEFAULT true,
    CONSTRAINT uq_niveles_orden UNIQUE (orden),
    CONSTRAINT chk_niveles_orden CHECK (orden BETWEEN 1 AND 4)
);

CREATE TABLE lecciones (
    id                   uuid         PRIMARY KEY,
    nivel_id             uuid         NOT NULL
        REFERENCES niveles (id),
    posicion             integer      NOT NULL,
    titulo               varchar(150) NOT NULL,
    tipo_actividad_final  varchar(20)  NOT NULL,
    version_vigente_id   uuid,
    fecha_creacion       timestamptz  NOT NULL DEFAULT now(),
    fecha_actualizacion  timestamptz  NOT NULL DEFAULT now(),
    activo               boolean      NOT NULL DEFAULT true,
    CONSTRAINT uq_posicion_por_nivel UNIQUE (nivel_id, posicion),
    CONSTRAINT chk_leccion_posicion CHECK (posicion BETWEEN 1 AND 4),
    CONSTRAINT chk_leccion_tipo_actividad CHECK (tipo_actividad_final <> '')
);

CREATE TABLE versiones_leccion (
    id               uuid         PRIMARY KEY,
    leccion_id       uuid         NOT NULL
        REFERENCES lecciones (id),
    numero_version   integer      NOT NULL,
    concepto         jsonb        NOT NULL,
    ejemplo          jsonb        NOT NULL,
    puntos_clave     jsonb        NOT NULL,
    fecha_publicacion timestamptz NOT NULL,
    publicada_por    varchar(100),
    CONSTRAINT uq_version_por_leccion UNIQUE (leccion_id, numero_version),
    CONSTRAINT uq_version_pertenece_a_leccion UNIQUE (leccion_id, id),
    CONSTRAINT chk_numero_version_positivo CHECK (numero_version > 0)
);

COMMENT ON TABLE versiones_leccion IS
    'Contenido histórico inmutable: nunca se sobreescribe una versión usada por variantes o intentos.';
