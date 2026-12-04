package com.eticadev.auth;

import com.eticadev.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * En modo demostración solo se crean cuentas ficticias. Así se puede probar el registro,
 * las aceptaciones y el flujo ARCO ante el profesor sin abrir registros públicos reales
 * mientras no estén completos los requisitos de privacidad.
 *
 * <p>La restricción de dominios se puede desactivar con
 * {@code eticadev.demo.restrict-email-domains=false} (perfil {@code academic-demo}), para
 * permitir cualquier correo durante la demostración.</p>
 */
@Component
public class DemoAccountPolicy {

    private final boolean activo;
    private final boolean restringirDominios;
    private final Set<String> dominios;

    public DemoAccountPolicy(
            @Value("${eticadev.legal.allow-demo:false}") boolean activo,
            @Value("${eticadev.demo.restrict-email-domains:true}") boolean restringirDominios,
            @Value("${eticadev.demo.email-domains:ejemplo.com,example.com,ficticio.com,demo.local,test.local}")
            String dominios) {
        this.activo = activo;
        this.restringirDominios = restringirDominios;
        this.dominios = Arrays.stream(dominios.split(","))
                .map(String::trim).map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    public void validar(String correoNormalizado) {
        if (!activo || !restringirDominios || correoNormalizado == null) {
            return;
        }
        int arroba = correoNormalizado.lastIndexOf('@');
        String dominio = arroba < 0 ? "" : correoNormalizado.substring(arroba + 1);
        boolean ficticio = dominios.stream().anyMatch(d -> dominio.equals(d) || dominio.endsWith("." + d));
        if (!ficticio) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "En modo demostración solo se aceptan cuentas ficticias. "
                    + "Dominios permitidos: " + String.join(", ", dominios) + ".");
        }
    }
}
