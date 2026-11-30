package com.eticadev.legal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RegistroPrivacidadRepository extends JpaRepository<RegistroPrivacidadEntity, UUID> {
}
