-- ÉticaDev — V6: integridad intertabla no expresable en el DBML, índices parciales,
-- guardas de coherencia y funciones transaccionales de energía y supresión.
-- Todas las tablas de V1..V5 ya existen; aquí se cierran las FKs compuestas.

-- 1) La versión vigente y la versión aprobada deben pertenecer a su lección.
ALTER TABLE lecciones
    ADD CONSTRAINT fk_leccion_version_vigente
    FOREIGN KEY (id, version_vigente_id) REFERENCES versiones_leccion (leccion_id, id);

ALTER TABLE progreso_leccion
    ADD CONSTRAINT fk_progreso_version_aprobada
    FOREIGN KEY (leccion_id, version_aprobada_id) REFERENCES versiones_leccion (leccion_id, id);

-- 2) Variante, sesión e intento deben compartir el mismo ámbito (lección o nivel).
ALTER TABLE sesiones_evaluacion
    ADD CONSTRAINT fk_sesion_evaluacion_variante_leccion
    FOREIGN KEY (variante_id, leccion_id) REFERENCES variantes_actividad (id, leccion_id),
    ADD CONSTRAINT fk_sesion_evaluacion_variante_nivel
    FOREIGN KEY (variante_id, nivel_id) REFERENCES variantes_actividad (id, nivel_id);

ALTER TABLE intentos_evaluacion
    ADD CONSTRAINT fk_intento_variante_leccion
    FOREIGN KEY (variante_id, leccion_id) REFERENCES variantes_actividad (id, leccion_id),
    ADD CONSTRAINT fk_intento_variante_nivel
    FOREIGN KEY (variante_id, nivel_id) REFERENCES variantes_actividad (id, nivel_id);

-- 3) Un evento XP no puede apuntar a intentos o repasos de otro usuario.
ALTER TABLE eventos_xp
    ADD CONSTRAINT fk_xp_intento_usuario
    FOREIGN KEY (usuario_id, referencia_intento_id)
        REFERENCES intentos_evaluacion (usuario_id, id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_xp_sesion_usuario
    FOREIGN KEY (usuario_id, referencia_sesion_id)
        REFERENCES sesiones_repaso (usuario_id, id) ON DELETE CASCADE;

-- 4) Reglas de recompensa: máximo teórico 16*100 + 4*200 + 15*20 = 2700 XP.
ALTER TABLE eventos_xp
    ADD CONSTRAINT chk_evento_xp_tipo CHECK
        (tipo_recompensa IN ('leccion', 'desafio_nivel', 'repaso')),
    ADD CONSTRAINT chk_evento_xp_clave_formato CHECK (
        clave_origen ~ '^lesson:[0-9a-fA-F-]{36}$'
        OR clave_origen ~ '^level:[0-9a-fA-F-]{36}$'
        OR clave_origen ~ '^review:(quiz|ahorcado|sopa_letras):(GENERAL|LEVEL:[0-9a-fA-F-]{36})$'
    ),
    ADD CONSTRAINT chk_evento_xp_origen_cantidad CHECK (
        (tipo_recompensa = 'leccion'      AND cantidad = 100 AND clave_origen LIKE 'lesson:%')
        OR (tipo_recompensa = 'desafio_nivel' AND cantidad = 200 AND clave_origen LIKE 'level:%')
        OR (tipo_recompensa = 'repaso'    AND cantidad = 20  AND clave_origen LIKE 'review:%')
    );

-- Las claves de origen deben apuntar a catálogos reales; evita fabricar
-- orígenes de XP y sostiene el máximo teórico de 2700 XP.
CREATE OR REPLACE FUNCTION trg_evento_xp_origen_existente() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_id uuid;
BEGIN
    IF NEW.clave_origen LIKE 'lesson:%' THEN
        v_id := substring(NEW.clave_origen from 8)::uuid;
        IF NOT EXISTS (SELECT 1 FROM lecciones WHERE id = v_id) THEN
            RAISE EXCEPTION 'La clave de XP no corresponde a una lección existente' USING ERRCODE = '23503';
        END IF;
    ELSIF NEW.clave_origen LIKE 'level:%' THEN
        v_id := substring(NEW.clave_origen from 7)::uuid;
        IF NOT EXISTS (SELECT 1 FROM niveles WHERE id = v_id) THEN
            RAISE EXCEPTION 'La clave de XP no corresponde a un nivel existente' USING ERRCODE = '23503';
        END IF;
    ELSIF NEW.clave_origen LIKE 'review:%:LEVEL:%' THEN
        v_id := substring(NEW.clave_origen from position('LEVEL:' in NEW.clave_origen) + 6)::uuid;
        IF NOT EXISTS (SELECT 1 FROM niveles WHERE id = v_id) THEN
            RAISE EXCEPTION 'La clave de XP no corresponde a un nivel existente' USING ERRCODE = '23503';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_evento_xp_origen_existente
    BEFORE INSERT OR UPDATE OF clave_origen ON eventos_xp
    FOR EACH ROW EXECUTE FUNCTION trg_evento_xp_origen_existente();

-- 5) La huella de idempotencia es un SHA-256, nunca un secreto en claro.
ALTER TABLE registros_idempotencia
    ADD CONSTRAINT chk_idempotencia_huella CHECK (huella_solicitud ~ '^[0-9a-fA-F]{64}$'),
    ADD CONSTRAINT chk_idempotencia_codigo_http CHECK (codigo_http BETWEEN 100 AND 599);

-- 6) Índices parciales para consultas vigentes.
CREATE INDEX idx_sesion_auth_activa
    ON sesiones_autenticacion (usuario_id, fecha_expiracion) WHERE fecha_revocacion IS NULL;
CREATE INDEX idx_evaluacion_preparada_vigente
    ON sesiones_evaluacion (usuario_id, fecha_expiracion) WHERE estado = 'preparada';
CREATE INDEX idx_idempotencia_en_proceso
    ON registros_idempotencia (usuario_id, operacion, clave) WHERE estado = 'en_proceso';
CREATE INDEX idx_arco_pendiente
    ON solicitudes_arco (fecha_limite_respuesta) WHERE estado IN ('recibida', 'revision');

-- 7) Guardas de tipos de documento legal y coherencia de consentimientos.
CREATE OR REPLACE FUNCTION validar_version_documental(
    p_documento_id uuid, p_tipo_esperado varchar, p_uso varchar)
RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    v_tipo   varchar(30);
    v_activo boolean;
BEGIN
    SELECT tipo_documento, activo INTO v_tipo, v_activo
    FROM versiones_documentos_legales WHERE id = p_documento_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Versión documental inexistente para %', p_uso USING ERRCODE = '23503';
    END IF;
    IF v_tipo <> p_tipo_esperado OR NOT v_activo THEN
        RAISE EXCEPTION 'La versión documental debe ser % y activa para %', p_tipo_esperado, p_uso
            USING ERRCODE = '23514';
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION trg_aceptacion_legal_documento() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM validar_version_documental(NEW.documento_version_id, 'terminos', 'aceptación de términos');
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_aceptacion_legal_documento
    BEFORE INSERT OR UPDATE OF documento_version_id ON aceptaciones_legales
    FOR EACH ROW EXECUTE FUNCTION trg_aceptacion_legal_documento();

CREATE OR REPLACE FUNCTION trg_privacidad_documento() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM validar_version_documental(NEW.documento_version_id, 'privacidad', 'registro de privacidad');
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_privacidad_documento
    BEFORE INSERT OR UPDATE OF documento_version_id ON registros_privacidad
    FOR EACH ROW EXECUTE FUNCTION trg_privacidad_documento();

CREATE OR REPLACE FUNCTION trg_privacidad_consentimiento() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.tipo_evento = 'consentimiento_revocado'
       AND NOT EXISTS (
            SELECT 1 FROM registros_privacidad
            WHERE usuario_id = NEW.usuario_id
              AND finalidad = NEW.finalidad
              AND tipo_evento = 'consentimiento_otorgado'
       ) THEN
        RAISE EXCEPTION 'No se puede revocar un consentimiento sin otorgamiento previo'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_privacidad_consentimiento
    BEFORE INSERT OR UPDATE OF tipo_evento ON registros_privacidad
    FOR EACH ROW EXECUTE FUNCTION trg_privacidad_consentimiento();

-- 8) Las versiones de origen de una variante deben corresponder a su contexto.
CREATE OR REPLACE FUNCTION trg_variantes_fuentes_contexto() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_contexto       varchar(20);
    v_leccion        uuid;
    v_nivel          uuid;
    v_version_leccion uuid;
BEGIN
    SELECT contexto_tipo, leccion_id, nivel_id
      INTO v_contexto, v_leccion, v_nivel
      FROM variantes_actividad WHERE id = NEW.variante_id;

    SELECT leccion_id INTO v_version_leccion
      FROM versiones_leccion WHERE id = NEW.version_leccion_id;

    IF v_contexto = 'leccion' THEN
        IF v_version_leccion IS DISTINCT FROM v_leccion THEN
            RAISE EXCEPTION 'La versión fuente no pertenece a la lección de la variante'
                USING ERRCODE = '23514';
        END IF;
    ELSIF v_contexto = 'desafio_nivel' THEN
        IF NOT EXISTS (
            SELECT 1 FROM lecciones l
            WHERE l.id = v_version_leccion AND l.nivel_id = v_nivel
        ) THEN
            RAISE EXCEPTION 'La versión fuente no pertenece a una lección del nivel de la variante'
                USING ERRCODE = '23514';
        END IF;
    ELSE
        RAISE EXCEPTION 'Una variante de repaso no tiene fuente de lección fija'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_variantes_fuentes_contexto
    BEFORE INSERT OR UPDATE ON variantes_fuentes
    FOR EACH ROW EXECUTE FUNCTION trg_variantes_fuentes_contexto();

-- 9) La variante de una sesión (evaluación o repaso) debe ser de ese ámbito.
CREATE OR REPLACE FUNCTION trg_sesion_evaluacion_variante() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_contexto varchar(20);
BEGIN
    SELECT contexto_tipo INTO v_contexto FROM variantes_actividad WHERE id = NEW.variante_id;

    IF (NEW.leccion_id IS NOT NULL AND v_contexto <> 'leccion')
       OR (NEW.nivel_id IS NOT NULL AND v_contexto <> 'desafio_nivel') THEN
        RAISE EXCEPTION 'La variante no corresponde al ámbito de la sesión de evaluación'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_sesion_evaluacion_variante
    BEFORE INSERT OR UPDATE OF variante_id, leccion_id, nivel_id ON sesiones_evaluacion
    FOR EACH ROW EXECUTE FUNCTION trg_sesion_evaluacion_variante();

CREATE OR REPLACE FUNCTION trg_sesion_repaso_variante() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_contexto  varchar(20);
    v_tipo_juego varchar(20);
BEGIN
    SELECT contexto_tipo, tipo_juego INTO v_contexto, v_tipo_juego
      FROM variantes_actividad WHERE id = NEW.variante_id;

    IF v_contexto IS DISTINCT FROM 'repaso' OR v_tipo_juego IS DISTINCT FROM NEW.tipo_juego THEN
        RAISE EXCEPTION 'La sesión de repaso exige una variante de repaso del mismo juego'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_sesion_repaso_variante
    BEFORE INSERT OR UPDATE OF variante_id, tipo_juego ON sesiones_repaso
    FOR EACH ROW EXECUTE FUNCTION trg_sesion_repaso_variante();

-- 10) Recarga diferida: +1 energía por cada 21600 s completos, máximo 4.
--     Bloqueo de fila y actualización transaccional; el timer no es un cron.
CREATE OR REPLACE FUNCTION recargar_energia(p_usuario_id uuid)
RETURNS estado_energia LANGUAGE plpgsql AS $$
DECLARE
    v_estado  estado_energia;
    v_saltos  integer;
    v_nueva   integer;
    v_proxima timestamptz;
BEGIN
    SELECT * INTO v_estado FROM estado_energia
    WHERE usuario_id = p_usuario_id FOR UPDATE;

    IF NOT FOUND OR v_estado.energia_actual >= 4 THEN
        RETURN v_estado;
    END IF;
    IF v_estado.proxima_recarga_en IS NULL OR v_estado.proxima_recarga_en > now() THEN
        RETURN v_estado;
    END IF;

    v_saltos := FLOOR(EXTRACT(EPOCH FROM (now() - v_estado.proxima_recarga_en)) / 21600)::integer + 1;
    v_nueva  := LEAST(4, v_estado.energia_actual + v_saltos);

    IF v_nueva = 4 THEN
        v_proxima := NULL;
    ELSE
        v_proxima := v_estado.proxima_recarga_en + (v_saltos * INTERVAL '6 hours');
    END IF;

    UPDATE estado_energia
       SET energia_actual = v_nueva,
           proxima_recarga_en = v_proxima,
           version_optimista = version_optimista + 1,
           fecha_ultima_actualizacion = now()
     WHERE usuario_id = p_usuario_id
    RETURNING * INTO v_estado;

    RETURN v_estado;
END;
$$;

COMMENT ON FUNCTION recargar_energia(uuid) IS
    'Recarga bajo demanda con bloqueo de fila; 21600 s por energía, tope 4.';

-- 11) Supresión transaccional de cuenta: se borra dato personal y progreso,
--     se desvincula la constancia ARCO y permanecen los catálogos globales.
CREATE OR REPLACE FUNCTION suprimir_cuenta_usuario(p_usuario_id uuid)
RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM usuarios WHERE id = p_usuario_id FOR UPDATE;
    IF NOT FOUND THEN
        RETURN;
    END IF;

    DELETE FROM eventos_xp            WHERE usuario_id = p_usuario_id;
    DELETE FROM insignias_usuario     WHERE usuario_id = p_usuario_id;
    DELETE FROM aceptaciones_legales  WHERE usuario_id = p_usuario_id;
    DELETE FROM registros_privacidad  WHERE usuario_id = p_usuario_id;
    DELETE FROM sesiones_autenticacion WHERE usuario_id = p_usuario_id;
    DELETE FROM intentos_evaluacion   WHERE usuario_id = p_usuario_id;
    DELETE FROM sesiones_evaluacion   WHERE usuario_id = p_usuario_id;
    DELETE FROM sesiones_repaso       WHERE usuario_id = p_usuario_id;
    DELETE FROM registros_idempotencia WHERE usuario_id = p_usuario_id;
    DELETE FROM progreso_leccion      WHERE usuario_id = p_usuario_id;
    DELETE FROM progreso_nivel        WHERE usuario_id = p_usuario_id;
    DELETE FROM estado_energia        WHERE usuario_id = p_usuario_id;

    UPDATE solicitudes_arco
       SET usuario_id = NULL,
           fecha_supresion_bd = now()
     WHERE usuario_id = p_usuario_id;

    DELETE FROM usuarios WHERE id = p_usuario_id;
END;
$$;

COMMENT ON FUNCTION suprimir_cuenta_usuario(uuid) IS
    'Elimina cuenta y datos personales en una transacción; conserva catálogos y constancia ARCO mínima.';
