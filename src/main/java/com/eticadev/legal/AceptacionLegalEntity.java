package com.eticadev.legal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Evidencia separada de la aceptacion de Terminos (no equivale a la lectura del Aviso). */
@Entity
@Table(name = "aceptaciones_legales")
public class AceptacionLegalEntity {

    @Id
    public UUID id;

    @Column(name = "usuario_id", nullable = false)
    public UUID usuarioId;

    @Column(name = "documento_version_id", nullable = false)
    public UUID documentoVersionId;

    @Column(name = "fecha_aceptacion", nullable = false)
    public OffsetDateTime fechaAceptacion;

    @Column(name = "metodo_aceptacion", nullable = false, length = 50)
    public String metodoAceptacion;

    public AceptacionLegalEntity() {
    }
}
