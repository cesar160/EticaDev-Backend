package com.eticadev.legal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Version inmutable de Terminos o Aviso de Privacidad. */
@Entity
@Table(name = "versiones_documentos_legales")
public class LegalVersionEntity {

    @Id
    public UUID id;

    @Column(name = "tipo_documento", nullable = false, length = 30)
    public String tipoDocumento;

    @Column(name = "version_documento", nullable = false, length = 50)
    public String versionDocumento;

    @Column(name = "contenido", nullable = false, columnDefinition = "text")
    public String contenido;

    @Column(name = "hash_contenido", nullable = false, length = 64)
    public String hashContenido;

    @Column(name = "fecha_publicacion", nullable = false)
    public OffsetDateTime fechaPublicacion;

    @Column(name = "activo", nullable = false)
    public boolean activo;

    public LegalVersionEntity() {
    }
}
