package com.eticadev.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSessionEntity, UUID> {

    /** Consulta sin bloqueo: permite comprobar revocacion antes de abrir una transaccion con lock. */
    Optional<AuthSessionEntity> findByRefreshTokenHash(String refreshTokenHash);

    /** Bloqueo de fila: dos renovaciones concurrentes no pueden rotar la misma sesion. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSessionEntity s where s.refreshTokenHash = :hash")
    Optional<AuthSessionEntity> findByHashForUpdate(@Param("hash") String hash);

    List<AuthSessionEntity> findByFamiliaId(UUID familiaId);

    List<AuthSessionEntity> findByUsuarioId(UUID usuarioId);
}
