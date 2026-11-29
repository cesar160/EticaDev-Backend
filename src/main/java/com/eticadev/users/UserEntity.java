package com.eticadev.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Tabla usuarios (v6). La contraseña solo existe como password_hash (Argon2id). */
@Entity
@Table(name = "usuarios")
public class UserEntity {

    @Id
    public UUID id;

    @Column(name = "nombre", nullable = false, length = 100)
    public String nombre;

    @Column(name = "correo_normalizado", nullable = false, length = 255, unique = true)
    public String correoNormalizado;

    @Column(name = "correo_original", nullable = false, length = 255)
    public String correoOriginal;

    @Column(name = "edad_declarada", nullable = false)
    public int edadDeclarada;

    @Column(name = "password_hash", nullable = false, length = 255)
    public String passwordHash;

    @Column(name = "fecha_creacion", nullable = false)
    public OffsetDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    public OffsetDateTime fechaActualizacion;

    @Column(name = "estado_cuenta", nullable = false, length = 25)
    public String estadoCuenta;

    @Column(name = "fecha_restriccion")
    public OffsetDateTime fechaRestriccion;

    public UserEntity() {
    }
}
