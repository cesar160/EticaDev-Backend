package com.eticadev.auth;

import com.eticadev.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate-limit basico de credenciales: 5 fallos por correo en 15 minutos.
 * En memoria: suficiente para desarrollo; al desplegar en varias instancias debe
 * sustituirse por un contador compartido (Railway). Nunca registra el correo en logs.
 */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_FALLOS = 5;
    private static final Duration VENTANA = Duration.ofMinutes(15);

    private final Clock clock;
    private final Map<String, Deque<Instant>> fallos = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public void verificar(String correoNormalizado) {
        synchronized (fallos) {
            Deque<Instant> recientes = fallos.get(correoNormalizado);
            if (recientes == null) {
                return;
            }
            recientes.removeIf(instante -> !instante.isAfter(clock.instant().minus(VENTANA)));
            if (recientes.size() >= MAX_FALLOS) {
                long restantes = Math.max(1, VENTANA.minusSeconds(
                        clock.instant().getEpochSecond() - recientes.getFirst().getEpochSecond()).toSeconds());
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                        "Demasiados intentos. Intenta de nuevo más tarde.",
                        Map.of("Retry-After", Long.toString(restantes)));
            }
        }
    }

    public void registrarFallo(String correoNormalizado) {
        synchronized (fallos) {
            fallos.computeIfAbsent(correoNormalizado, clave -> new ArrayDeque<>())
                    .addLast(clock.instant());
        }
    }

    public void limpiar(String correoNormalizado) {
        synchronized (fallos) {
            fallos.remove(correoNormalizado);
        }
    }
}
