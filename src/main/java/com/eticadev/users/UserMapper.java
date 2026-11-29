package com.eticadev.users;

import com.eticadev.auth.dto.UserResponse;
import org.springframework.stereotype.Component;

/** Traduccion estado_cuenta -> accountStatus del contrato, sin exponer campos sensibles. */
@Component
public class UserMapper {

    public UserResponse toResponse(UserEntity usuario) {
        String estado = switch (usuario.estadoCuenta) {
            case "activa" -> "ACTIVE";
            case "restringida" -> "RESTRICTED";
            case "en_bloqueo" -> "BLOCKED";
            default -> "RESTRICTED";
        };
        return new UserResponse(usuario.id, usuario.nombre, usuario.correoOriginal,
                usuario.edadDeclarada, estado,
                usuario.fechaCreacion.toInstant(), usuario.fechaActualizacion.toInstant());
    }
}
