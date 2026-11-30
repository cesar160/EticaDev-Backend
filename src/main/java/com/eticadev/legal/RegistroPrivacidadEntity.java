package com.eticadev.legal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Bitacora minima de privacidad: aviso presentado/leido y decisiones de consentimiento. */
@Entity
@Table(name = "registros_privacidad")
public class RegistroPrivacidadEntity {

    @Id
    public UUID id;

    @Column(name = "usuario_id", nullable = false)
    public UUID usuarioId;

    @Column(name = "documento_version_id", nullable = false)
    public UUID documentoVersionId;

    @Column(name = "finalidad", length = 100)
    public String finalidad;

    @Column(name = "tipo_evento", nullable = false, length = 35)
    public String tipoEvento;

    @Column(name = "canal", nullable = false, length = 30)
    public String canal;

    @Column(name = "metodo", length = 60)
    public String metodo;

    @Column(name = "fecha_evento", nullable = false)
    public OffsetDateTime fechaEvento;

    @Column(name = "clave_idempotencia", length = 100)
    public String claveIdempotencia;

    public RegistroPrivacidadEntity() {
    }
}
