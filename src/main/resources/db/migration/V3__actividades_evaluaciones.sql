-- ÉticaDev — V3: variantes de actividad, fuentes, sesiones de evaluación preparadas
-- e intentos inmutables. Las FKs compuestas que verifican el ámbito de la variante
-- se añaden en V6 (dependen de índices únicos declarados aquí).

CREATE TABLE variantes_actividad (
    id               uuid         PRIMARY KEY,
    contexto_tipo    varchar(20)  NOT NULL,
    leccion_id       uuid
        REFERENCES lecciones (id),
    nivel_id         uuid
        REFERENCES niveles (id),
    tipo_juego       varchar(20)  NOT NULL,
    contenido        jsonb        NOT NULL,
    claves_respuesta jsonb        NOT NULL,
    version_esquema  integer      NOT NULL,
    validada         boolean      NOT NULL DEFAULT false,
    fecha_validacion timestamptz,
    validador_por    varchar(100),
    fecha_creacion   timestamptz  NOT NULL DEFAULT now(),
    activa           boolean      NOT NULL DEFAULT true,
    CONSTRAINT chk_variante_contexto_tipo CHECK
        (contexto_tipo IN ('leccion', 'desafio_nivel', 'repaso')),
    CONSTRAINT chk_variante_tipo_juego CHECK
        (tipo_juego IN ('quiz', 'ahorcado', 'sopa_letras')),
    CONSTRAINT chk_variante_contexto_coherente CHECK (
        (contexto_tipo = 'leccion' AND leccion_id IS NOT NULL AND nivel_id IS NULL)
        OR (contexto_tipo = 'desafio_nivel' AND nivel_id IS NOT NULL
            AND leccion_id IS NULL AND tipo_juego = 'quiz')
        OR (contexto_tipo = 'repaso' AND leccion_id IS NULL AND nivel_id IS NULL)
    ),
    CONSTRAINT chk_version_esquema_positiva CHECK (version_esquema > 0)
);

COMMENT ON COLUMN variantes_actividad.claves_respuesta IS
    'Secreto de servidor: jamás entregar al cliente ni registrar en logs.';

-- Habilitan las FKs compuestas (variante_id, leccion_id) y (variante_id, nivel_id).
CREATE UNIQUE INDEX uq_variante_contexto_leccion
    ON variantes_actividad (id, leccion_id);
CREATE UNIQUE INDEX uq_variante_contexto_nivel
    ON variantes_actividad (id, nivel_id);

CREATE TABLE variantes_fuentes (
    variante_id       uuid NOT NULL
        REFERENCES variantes_actividad (id) ON DELETE CASCADE,
    version_leccion_id uuid NOT NULL
        REFERENCES versiones_leccion (id),
    CONSTRAINT pk_variantes_fuentes PRIMARY KEY (variante_id, version_leccion_id)
);

CREATE TABLE sesiones_evaluacion (
    id                uuid         PRIMARY KEY,
    usuario_id        uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    variante_id       uuid         NOT NULL
        REFERENCES variantes_actividad (id),
    leccion_id        uuid
        REFERENCES lecciones (id),
    nivel_id          uuid
        REFERENCES niveles (id),
    token_jti         uuid         NOT NULL,
    estado            varchar(20)  NOT NULL DEFAULT 'preparada',
    fecha_inicio      timestamptz  NOT NULL DEFAULT now(),
    fecha_expiracion  timestamptz  NOT NULL,
    fecha_consumo     timestamptz,
    clave_preparacion varchar(100),
    CONSTRAINT uq_sesion_evaluacion_jti UNIQUE (token_jti),
    CONSTRAINT uq_evaluacion_preparacion_idempotente UNIQUE (usuario_id, clave_preparacion),
    CONSTRAINT chk_sesion_evaluacion_contexto CHECK (
        (leccion_id IS NOT NULL AND nivel_id IS NULL)
        OR (leccion_id IS NULL AND nivel_id IS NOT NULL)
    ),
    CONSTRAINT chk_sesion_evaluacion_estado CHECK
        (estado IN ('preparada', 'consumida', 'expirada')),
    CONSTRAINT chk_sesion_evaluacion_vigencia CHECK (fecha_expiracion > fecha_inicio)
);

CREATE INDEX idx_evaluacion_usuario_estado
    ON sesiones_evaluacion (usuario_id, estado, fecha_expiracion);

CREATE TABLE intentos_evaluacion (
    id                    uuid         PRIMARY KEY,
    sesion_evaluacion_id  uuid         NOT NULL
        REFERENCES sesiones_evaluacion (id),
    usuario_id            uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    variante_id           uuid         NOT NULL
        REFERENCES variantes_actividad (id),
    leccion_id            uuid
        REFERENCES lecciones (id),
    nivel_id              uuid
        REFERENCES niveles (id),
    numero_intento        integer      NOT NULL,
    estado                varchar(20)  NOT NULL,
    aciertos              integer      NOT NULL,
    total_items           integer      NOT NULL,
    aprobado              boolean      NOT NULL,
    energia_descontada    integer      NOT NULL DEFAULT 0,
    respuestas_usuario    jsonb        NOT NULL,
    fecha_inicio          timestamptz  NOT NULL,
    fecha_cierre          timestamptz,
    idempotency_key       varchar(100) NOT NULL,
    CONSTRAINT uq_intento_por_sesion UNIQUE (sesion_evaluacion_id),
    CONSTRAINT uq_intento_idempotente UNIQUE (usuario_id, idempotency_key),
    CONSTRAINT uq_intentos_usuario_id UNIQUE (usuario_id, id),
    CONSTRAINT chk_contexto_evaluacion CHECK (
        (leccion_id IS NOT NULL AND nivel_id IS NULL)
        OR (leccion_id IS NULL AND nivel_id IS NOT NULL)
    ),
    CONSTRAINT chk_puntaje_intento CHECK
        (total_items > 0 AND aciertos >= 0 AND aciertos <= total_items),
    CONSTRAINT chk_energia_descontada CHECK (energia_descontada BETWEEN 0 AND 4)
);

COMMENT ON COLUMN intentos_evaluacion.respuestas_usuario IS
    'Respuestas del usuario; las claves correctas se comparan sólo en servidor.';

CREATE INDEX idx_intentos_usuario_fecha
    ON intentos_evaluacion (usuario_id, fecha_inicio);
