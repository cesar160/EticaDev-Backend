-- ÉticaDev — V5: derechos ARCO, constancia mínima e idempotencia de operaciones.
-- La constancia ARCO se desvincula del usuario (FK SET NULL) al suprimir la cuenta.

CREATE TABLE solicitudes_arco (
    id                        uuid         PRIMARY KEY,
    folio                     uuid         NOT NULL,
    usuario_id                uuid
        REFERENCES usuarios (id) ON DELETE SET NULL,
    tipo_derecho              varchar(20)  NOT NULL,
    estado                    varchar(30)  NOT NULL DEFAULT 'recibida',
    canal                     varchar(25)  NOT NULL,
    origen_solicitud          varchar(35)  NOT NULL,
    fecha_solicitud           timestamptz  NOT NULL DEFAULT now(),
    fecha_limite_respuesta    timestamptz  NOT NULL,
    fecha_respuesta           timestamptz,
    fecha_limite_ejecucion    timestamptz,
    fecha_inicio_bloqueo      timestamptz,
    fecha_fin_bloqueo         timestamptz,
    fecha_supresion_bd        timestamptz,
    fecha_cierre              timestamptz,
    fecha_depuracion_constancia timestamptz,
    codigo_resolucion         varchar(60),
    CONSTRAINT uq_solicitud_arco_folio UNIQUE (folio),
    CONSTRAINT chk_tipo_arco CHECK
        (tipo_derecho IN ('acceso', 'rectificacion', 'cancelacion', 'oposicion')),
    CONSTRAINT chk_origen_solicitud CHECK
        (origen_solicitud IN ('eliminar_cuenta_perfil', 'ejercicio_arco')),
    CONSTRAINT chk_eliminar_cuenta_es_cancelacion CHECK
        (origen_solicitud <> 'eliminar_cuenta_perfil' OR tipo_derecho = 'cancelacion'),
    CONSTRAINT chk_estado_arco CHECK
        (estado IN ('recibida', 'revision', 'procedente', 'improcedente',
                    'bloqueo', 'ejecutada', 'cerrada')),
    CONSTRAINT chk_canal_arco CHECK (canal IN ('app', 'correo', 'otro'))
);

COMMENT ON TABLE solicitudes_arco IS
    'Sin nombre, correo, contraseña ni texto libre con PII. Plazos y retención se fijan por política jurídica real, no aquí.';

CREATE INDEX idx_solicitudes_usuario_estado ON solicitudes_arco (usuario_id, estado);
CREATE INDEX idx_solicitudes_plazo ON solicitudes_arco (fecha_limite_respuesta, estado);

CREATE TABLE eventos_solicitud_arco (
    id                uuid         PRIMARY KEY,
    solicitud_id      uuid         NOT NULL
        REFERENCES solicitudes_arco (id) ON DELETE CASCADE,
    tipo_evento       varchar(40)  NOT NULL,
    actor_tipo        varchar(20)  NOT NULL,
    fecha_evento      timestamptz  NOT NULL DEFAULT now(),
    codigo_resultado  varchar(60),
    CONSTRAINT chk_evento_arco_tipo CHECK
        (tipo_evento IN ('recibida', 'identidad_validada', 'respuesta',
                         'bloqueo', 'supresion', 'cierre')),
    CONSTRAINT chk_evento_arco_actor CHECK
        (actor_tipo IN ('usuario', 'sistema', 'responsable'))
);

CREATE INDEX idx_eventos_arco_cronologia
    ON eventos_solicitud_arco (solicitud_id, fecha_evento);

CREATE TABLE registros_idempotencia (
    id                uuid         PRIMARY KEY,
    usuario_id        uuid         NOT NULL
        REFERENCES usuarios (id) ON DELETE CASCADE,
    operacion         varchar(80)  NOT NULL,
    clave             varchar(100) NOT NULL,
    huella_solicitud  varchar(64)  NOT NULL,
    estado            varchar(20)  NOT NULL DEFAULT 'en_proceso',
    codigo_http       integer,
    resultado_publico jsonb,
    fecha_creacion    timestamptz  NOT NULL DEFAULT now(),
    fecha_expiracion  timestamptz  NOT NULL,
    CONSTRAINT uq_idempotencia_operacion UNIQUE (usuario_id, operacion, clave),
    CONSTRAINT chk_idempotencia_estado CHECK (estado IN ('en_proceso', 'completada'))
);

COMMENT ON COLUMN registros_idempotencia.huella_solicitud IS
    'Huella no reversible de la carga; NUNCA contraseñas, tokens, PII ni respuestas secretas.';
COMMENT ON COLUMN registros_idempotencia.resultado_publico IS
    'Respuesta estable a devolver en reintentos; sin información privada adicional.';

CREATE INDEX idx_idempotencia_expiracion ON registros_idempotencia (fecha_expiracion);
