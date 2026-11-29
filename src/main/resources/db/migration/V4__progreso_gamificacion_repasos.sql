-- ÉticaDev — V4: progreso, energía, sesiones de repaso, XP e insignias.
-- Las FKs compuestas de versión aprobada y de referencias XP se añaden en V6.

CREATE TABLE progreso_leccion (
    id                     uuid         PRIMARY KEY,
    usuario_id             uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    leccion_id             uuid         NOT NULL
        REFERENCES lecciones (id),
    version_aprobada_id    uuid,
    estado                 varchar(20)  NOT NULL DEFAULT 'bloqueada',
    fecha_primera_aprobacion timestamptz,
    fecha_ultimo_intento   timestamptz,
    intentos_totales       integer      NOT NULL DEFAULT 0,
    mejor_puntaje          integer      NOT NULL DEFAULT 0,
    CONSTRAINT uq_progreso_usuario_leccion UNIQUE (usuario_id, leccion_id),
    CONSTRAINT chk_progreso_leccion_puntaje CHECK (mejor_puntaje >= 0 AND intentos_totales >= 0)
);

CREATE TABLE progreso_nivel (
    id                uuid         PRIMARY KEY,
    usuario_id        uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    nivel_id          uuid         NOT NULL
        REFERENCES niveles (id),
    estado            varchar(20)  NOT NULL DEFAULT 'bloqueado',
    fecha_aprobacion  timestamptz,
    fecha_desbloqueo  timestamptz,
    mejor_puntaje     integer      NOT NULL DEFAULT 0,
    intentos_totales  integer      NOT NULL DEFAULT 0,
    CONSTRAINT uq_progreso_usuario_nivel UNIQUE (usuario_id, nivel_id),
    CONSTRAINT chk_progreso_nivel_puntaje CHECK (mejor_puntaje >= 0 AND intentos_totales >= 0)
);

CREATE TABLE estado_energia (
    usuario_id               uuid    PRIMARY KEY
        REFERENCES usuarios (id) ON DELETE CASCADE,
    energia_actual           integer NOT NULL DEFAULT 4,
    proxima_recarga_en       timestamptz,
    fecha_ultima_actualizacion timestamptz NOT NULL DEFAULT now(),
    version_optimista        integer NOT NULL DEFAULT 0,
    CONSTRAINT chk_energia_0_a_4 CHECK (energia_actual BETWEEN 0 AND 4),
    CONSTRAINT chk_version_optimista CHECK (version_optimista >= 0)
);

CREATE TABLE sesiones_repaso (
    id                 uuid         PRIMARY KEY,
    usuario_id         uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    variante_id        uuid         NOT NULL
        REFERENCES variantes_actividad (id),
    tipo_juego         varchar(20)  NOT NULL,
    modo               varchar(20)  NOT NULL,
    nivel_id           uuid
        REFERENCES niveles (id),
    estado             varchar(20)  NOT NULL,
    fecha_creacion     timestamptz  NOT NULL DEFAULT now(),
    fecha_expiracion   timestamptz  NOT NULL,
    fecha_completado   timestamptz,
    resultado          jsonb,
    estado_juego       jsonb        NOT NULL,
    recompensa_otorgada boolean     NOT NULL DEFAULT false,
    CONSTRAINT uq_sesiones_usuario_id UNIQUE (usuario_id, id),
    CONSTRAINT chk_repaso_modo CHECK (modo IN ('general', 'por_nivel')),
    CONSTRAINT chk_repaso_nivel CHECK (
        (modo = 'general' AND nivel_id IS NULL)
        OR (modo = 'por_nivel' AND nivel_id IS NOT NULL)
    ),
    CONSTRAINT chk_repaso_tipo_juego CHECK
        (tipo_juego IN ('quiz', 'ahorcado', 'sopa_letras')),
    CONSTRAINT chk_repaso_vigencia CHECK (fecha_expiracion > fecha_creacion)
);

COMMENT ON COLUMN sesiones_repaso.estado_juego IS
    'Progreso privado de la partida (letras/errores, palabras, etc.). No se cobra energía.';

CREATE INDEX idx_repaso_usuario_fecha ON sesiones_repaso (usuario_id, fecha_creacion);

CREATE TABLE eventos_xp (
    id                    uuid         PRIMARY KEY,
    usuario_id            uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    tipo_recompensa       varchar(30)  NOT NULL,
    clave_origen          varchar(120) NOT NULL,
    cantidad              integer      NOT NULL,
    fecha_otorgamiento    timestamptz  NOT NULL DEFAULT now(),
    referencia_intento_id uuid,
    referencia_sesion_id  uuid,
    CONSTRAINT uq_evento_xp_usuario_origen UNIQUE (usuario_id, clave_origen),
    CONSTRAINT chk_cantidad_xp_no_cero CHECK (cantidad <> 0),
    CONSTRAINT chk_xp_un_origen CHECK (
        NOT (referencia_intento_id IS NOT NULL AND referencia_sesion_id IS NOT NULL)
    )
);

COMMENT ON COLUMN eventos_xp.clave_origen IS
    'Origen estable e inmutable: lesson:<id>, level:<id>, review:<juego>:GENERAL o review:<juego>:LEVEL:<nivelId>.';

CREATE INDEX idx_eventos_xp_fecha ON eventos_xp (usuario_id, fecha_otorgamiento);

CREATE TABLE insignias (
    id             varchar(32) PRIMARY KEY,
    nombre         varchar(100) NOT NULL,
    descripcion    text         NOT NULL,
    icono          varchar(100),
    regla_desbloqueo text       NOT NULL,
    orden_visual   integer      NOT NULL,
    activa         boolean      NOT NULL DEFAULT true,
    CONSTRAINT uq_insignia_orden_visual UNIQUE (orden_visual)
);

CREATE TABLE insignias_usuario (
    id                uuid        PRIMARY KEY,
    usuario_id        uuid        NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    insignia_id       varchar(32) NOT NULL
        REFERENCES insignias (id),
    fecha_obtencion   timestamptz NOT NULL DEFAULT now(),
    referencia_origen varchar(200),
    CONSTRAINT uq_insignia_por_usuario UNIQUE (usuario_id, insignia_id)
);

CREATE INDEX idx_insignias_recientes ON insignias_usuario (usuario_id, fecha_obtencion);
