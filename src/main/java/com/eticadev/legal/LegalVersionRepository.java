package com.eticadev.legal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LegalVersionRepository extends JpaRepository<LegalVersionEntity, UUID> {

    Optional<LegalVersionEntity> findByTipoDocumentoAndActivoTrue(String tipoDocumento);
}
