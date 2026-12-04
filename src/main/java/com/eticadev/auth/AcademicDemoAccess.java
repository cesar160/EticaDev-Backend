package com.eticadev.auth;

import com.eticadev.common.ApiException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Código introducido por el participante, exigido solo para el alta en academic-demo.
 *
 * <p>Se puede desactivar con {@code eticadev.demo.require-access-code=false} (perfil
 * {@code academic-demo}); en ese caso no se exige encabezado ni variable de entorno.</p>
 */
@Component
public class AcademicDemoAccess {
    private final boolean activo;
    private final String codigo;

    public AcademicDemoAccess(Environment environment,
                              @Value("${eticadev.demo.require-access-code:true}") boolean requerido,
                              @Value("${eticadev.demo.access-code:}") String codigo) {
        this.activo = requerido && Arrays.asList(environment.getActiveProfiles()).contains("academic-demo");
        this.codigo = codigo;
    }

    @PostConstruct
    void validarConfiguracion() {
        if (activo && (codigo.length() < 24 || codigo.isBlank())) {
            throw new IllegalStateException("academic-demo requiere ETICADEV_DEMO_ACCESS_CODE de 24+ caracteres.");
        }
    }

    public void exigir(String recibido) {
        if (!activo) return;
        byte[] esperado = codigo.getBytes(StandardCharsets.UTF_8);
        byte[] propuesto = recibido == null ? new byte[0] : recibido.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(esperado, propuesto)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEMO_ACCESS_DENIED",
                    "Código de acceso de demostración incorrecto.");
        }
    }
}
