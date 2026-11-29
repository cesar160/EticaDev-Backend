package com.eticadev.legal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LegalVersionRepository extends JpaRepository<LegalVersionEntity, UUID> {
}
