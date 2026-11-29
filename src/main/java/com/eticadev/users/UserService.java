package com.eticadev.users;

import com.eticadev.auth.AuthSessionEntity;
import com.eticadev.auth.AuthSessionRepository;
import com.eticadev.auth.LoginAttemptLimiter;
import com.eticadev.auth.dto.UserResponse;
import com.eticadev.common.ApiException;
import com.eticadev.users.dto.ChangePasswordRequest;
import com.eticadev.users.dto.UpdateNameRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Perfil propio: solo nombre y contraseña; correo y edad se corrigen por via ARCO. */
@Service
@Transactional
public class UserService {

    private final UserRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter limiter;
    private final UserMapper mapper;
    private final Clock clock;

    public UserService(UserRepository users, AuthSessionRepository sessions, PasswordEncoder passwordEncoder,
                       LoginAttemptLimiter limiter, UserMapper mapper, Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.limiter = limiter;
        this.mapper = mapper;
        this.clock = clock;
    }

    public UserResponse perfil(UUID userId) {
        return mapper.toResponse(usuarioActivo(userId));
    }

    public UserResponse cambiarNombre(UUID userId, UpdateNameRequest request) {
        UserEntity usuario = usuarioActivo(userId);
        usuario.nombre = request.name().trim();
        usuario.fechaActualizacion = OffsetDateTime.from(clock.instant().atOffset(ZoneOffset.UTC));
        return mapper.toResponse(users.save(usuario));
    }

    public void cambiarPassword(UUID userId, ChangePasswordRequest request) {
        UserEntity usuario = usuarioActivo(userId);
        String claveLimitador = "pw:" + usuario.correoNormalizado;
        limiter.verificar(claveLimitador);
        if (!passwordEncoder.matches(request.currentPassword(), usuario.passwordHash)) {
            limiter.registrarFallo(claveLimitador);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "La contraseña actual no es correcta.");
        }
        limiter.limpiar(claveLimitador);

        Instant ahora = clock.instant();
        usuario.passwordHash = passwordEncoder.encode(request.newPassword());
        usuario.fechaActualizacion = OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC));
        users.save(usuario);
        for (AuthSessionEntity sesion : sessions.findByUsuarioId(userId)) {
            if (sesion.fechaRevocacion == null) {
                sesion.revocar(ahora, "cambio_password");
            }
        }
    }

    private UserEntity usuarioActivo(UUID userId) {
        UserEntity usuario = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesión inválida."));
        if (!"activa".equals(usuario.estadoCuenta)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_RESTRICTED", "La cuenta no está disponible.");
        }
        return usuario;
    }
}
