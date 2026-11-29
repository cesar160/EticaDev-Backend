package com.eticadev.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Sesion de autenticacion: solo hash del refresh opaco, nunca el token original. */
@Entity
@Table(name = "sesiones_autenticacion")
public class AuthSessionEntity {

    @Id
    public UUID id;

    @Column(name = "usuario_id", nullable = false)
    public UUID usuarioId;

    @Column(name = "familia_id", nullable = false)
    public UUID familiaId;

    @Column(name = "refresh_token_hash", nullable = false, length = 255, unique = true)
    public String refreshTokenHash;

    @Column(name = "plataforma", nullable = false, length = 15)
    public String plataforma;

    @Column(name = "fecha_creacion", nullable = false)
    public OffsetDateTime fechaCreacion;

    @Column(name = "fecha_expiracion", nullable = false)
    public OffsetDateTime fechaExpiracion;

    @Column(name = "fecha_expiracion_familia", nullable = false)
    public OffsetDateTime fechaExpiracionFamilia;

    @Column(name = "fecha_ultimo_uso")
    public OffsetDateTime fechaUltimoUso;

    @Column(name = "fecha_revocacion")
    public OffsetDateTime fechaRevocacion;

    @Column(name = "motivo_revocacion", length = 40)
    public String motivoRevocacion;

    public AuthSessionEntity() {
    }

    public void revocar(Instant cuando, String motivo) {
        this.fechaRevocacion = OffsetDateTime.from(cuando.atOffset(java.time.ZoneOffset.UTC));
        this.motivoRevocacion = motivo;
    }
}
