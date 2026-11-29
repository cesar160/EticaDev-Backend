-- ÉticaDev — V1: cuentas, documentos legales, privacidad y sesiones de autenticación.
-- Fuente: docs/db/modelo-bd-v6.dbml (22 tablas) + ESPECIFICACION_POSTGRESQL.md.
-- Convenciones: TIMESTAMPTZ UTC; el refresh token opaco NUNCA se guarda en claro,
-- sólo su hash. Sin seeds de personas, textos legales ni credenciales.

CREATE TABLE usuarios (
    id                    uuid          PRIMARY KEY,
    nombre                varchar(100) NOT NULL,
    correo_normalizado    varchar(255) NOT NULL,
    correo_original       varchar(255) NOT NULL,
    edad_declarada        integer       NOT NULL,
    password_hash         varchar(255) NOT NULL,
    fecha_creacion        timestamptz   NOT NULL DEFAULT now(),
    fecha_actualizacion   timestamptz   NOT NULL DEFAULT now(),
    estado_cuenta         varchar(25)   NOT NULL DEFAULT 'activa',
    fecha_restriccion     timestamptz,
    CONSTRAINT uq_usuarios_correo_normalizado UNIQUE (correo_normalizado),
    CONSTRAINT chk_usuarios_estado_cuenta CHECK (estado_cuenta IN ('activa', 'restringida', 'en_bloqueo')),
    CONSTRAINT chk_usuarios_mayoria_edad CHECK (edad_declarada >= 18)
);

COMMENT ON COLUMN usuarios.password_hash IS 'Hash Argon2id generado por Spring Security; prohibido guardar contraseña en claro.';
COMMENT ON COLUMN usuarios.correo_normalizado IS 'Correo normalizado por el backend; clave única del negocio.';

CREATE TABLE versiones_documentos_legales (
    id                uuid         PRIMARY KEY,
    tipo_documento    varchar(30)  NOT NULL,
    version_documento varchar(50)  NOT NULL,
    contenido         text         NOT NULL,
    hash_contenido    varchar(64)  NOT NULL,
    fecha_publicacion timestamptz  NOT NULL,
    activo            boolean      NOT NULL DEFAULT true,
    CONSTRAINT uq_tipo_version_documento UNIQUE (tipo_documento, version_documento),
    CONSTRAINT chk_documento_legal_tipo CHECK (tipo_documento IN ('terminos', 'privacidad')),
    CONSTRAINT chk_documento_legal_hash CHECK (hash_contenido ~ '^[0-9a-fA-F]{64}$')
);

-- Una sola versión activa por tipo de documento legal.
CREATE UNIQUE INDEX uq_documento_legal_activo_por_tipo
    ON versiones_documentos_legales (tipo_documento) WHERE activo;

CREATE TABLE aceptaciones_legales (
    id                   uuid         PRIMARY KEY,
    usuario_id           uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    documento_version_id uuid         NOT NULL
        REFERENCES versiones_documentos_legales (id),
    fecha_aceptacion     timestamptz  NOT NULL DEFAULT now(),
    metodo_aceptacion    varchar(50)  NOT NULL,
    CONSTRAINT uq_usuario_version_aceptada UNIQUE (usuario_id, documento_version_id)
);

CREATE TABLE registros_privacidad (
    id                  uuid         PRIMARY KEY,
    usuario_id          uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    documento_version_id uuid        NOT NULL
        REFERENCES versiones_documentos_legales (id),
    finalidad           varchar(100),
    tipo_evento         varchar(35)  NOT NULL,
    canal               varchar(30)  NOT NULL DEFAULT 'app',
    metodo              varchar(60),
    fecha_evento        timestamptz  NOT NULL DEFAULT now(),
    clave_idempotencia  varchar(100),
    CONSTRAINT uq_evento_privacidad_idempotente UNIQUE (usuario_id, clave_idempotencia),
    CONSTRAINT chk_registros_privacidad_tipo CHECK (
        tipo_evento IN ('aviso_presentado', 'aviso_lectura_confirmada',
                        'consentimiento_otorgado', 'consentimiento_rechazado',
                        'consentimiento_revocado')
    ),
    CONSTRAINT chk_registros_privacidad_finalidad CHECK (
        ((tipo_evento IN ('aviso_presentado', 'aviso_lectura_confirmada') AND finalidad IS NULL)
         OR (tipo_evento NOT IN ('aviso_presentado', 'aviso_lectura_confirmada') AND finalidad IS NOT NULL))
    ),
    CONSTRAINT chk_registros_privacidad_canal CHECK (canal IN ('app', 'portal', 'otro'))
);

CREATE INDEX idx_privacidad_usuario_finalidad_fecha
    ON registros_privacidad (usuario_id, finalidad, fecha_evento);
CREATE INDEX idx_privacidad_version_fecha
    ON registros_privacidad (documento_version_id, fecha_evento);

CREATE TABLE sesiones_autenticacion (
    id                        uuid          PRIMARY KEY,
    usuario_id                uuid          NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    familia_id                uuid          NOT NULL,
    refresh_token_hash        varchar(255)  NOT NULL,
    plataforma                varchar(15)   NOT NULL,
    fecha_creacion            timestamptz   NOT NULL DEFAULT now(),
    fecha_expiracion          timestamptz   NOT NULL,
    fecha_expiracion_familia  timestamptz   NOT NULL,
    fecha_ultimo_uso          timestamptz,
    fecha_revocacion          timestamptz,
    motivo_revocacion         varchar(40),
    CONSTRAINT uq_sesion_auth_refresh_hash UNIQUE (refresh_token_hash),
    CONSTRAINT chk_auth_plataforma CHECK (plataforma IN ('android', 'web')),
    CONSTRAINT chk_auth_vigencia_familia CHECK (fecha_expiracion <= fecha_expiracion_familia)
);

COMMENT ON COLUMN sesiones_autenticacion.refresh_token_hash IS
    'Hash del refresh opaco de 256 bits; el token original nunca se persiste.';

CREATE INDEX idx_sesion_auth_usuario_revocacion
    ON sesiones_autenticacion (usuario_id, fecha_revocacion);
CREATE INDEX idx_sesion_auth_familia
    ON sesiones_autenticacion (familia_id, fecha_creacion);
