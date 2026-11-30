package com.eticadev.legal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LegalVersionRepository extends JpaRepository<LegalVersionEntity, UUID> {

    /** Unica version publicada por tipo (garantizada por el indice uq_documento_legal_activo_por_tipo). */
    Optional<LegalVersionEntity> findByTipoDocumentoAndActivoTrue(String tipoDocumento);
}
