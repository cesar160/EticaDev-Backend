package com.eticadev.auth;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Revoca una familia completa en su propia transaccion. Se usa cuando se detecta reutilizacion
 * de un refresh ya consumido: la peticion termina en 401 y, aun asi, la revocacion debe persistir.
 */
@Service
public class AuthSessionRevoker {

    private final AuthSessionRepository sessions;
    private final Clock clock;

    public AuthSessionRevoker(AuthSessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revocarFamilia(UUID familiaId, String motivo) {
        for (AuthSessionEntity sesion : sessions.findByFamiliaId(familiaId)) {
            if (sesion.fechaRevocacion == null) {
                sesion.revocar(clock.instant(), motivo);
            }
        }
    }
}
