package com.eticadev.legal;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Control de publicación de los textos legales (contrato 06, reglas 6, 8 y 20).
 *
 * <p>{@code activo=true} es un estado técnico de la base de datos, NO una aprobación jurídica.
 * La aprobación se acredita con datos reales suministrados por entorno. En producción, si falta
 * cualquiera de esos datos, el backend bloquea la activación: no sirve documentos como
 * PUBLICADO y rechaza el registro. Los modos BORRADOR y DEMO nunca se habilitan en producción.</p>
 */
@Component
public class LegalPublicationConfig {

    /** Aviso visible que acompaña a todo documento de demostración académica. */
    public static final String AVISO_DEMO =
            "DOCUMENTO DE DEMOSTRACIÓN ACADÉMICA. Ejemplo para la clase de Ética y Legislación "
            + "en Tecnologías de la Información. NO está aprobado para publicación, NO constituye "
            + "un aviso de privacidad ni términos vigentes. Se usa solo con cuentas y datos ficticios.";

    /** Aviso visible para borradores: texto de trabajo, nunca entregado a clientes por defecto. */
    public static final String AVISO_BORRADOR =
            "DOCUMENTO EN BORRADOR. Texto de trabajo no aprobado, con marcadores [[...]] pendientes. "
            + "Uso exclusivo de desarrollo; no constituye aviso de privacidad ni términos vigentes.";

    private static final Logger log = LoggerFactory.getLogger(LegalPublicationConfig.class);

    private final Environment environment;
    private final boolean permitirBorradores;
    private final boolean permitirDemo;
    private final boolean aprobacionCompleta;
    private final List<String> faltantes;

    public LegalPublicationConfig(
            Environment environment,
            @Value("${eticadev.legal.allow-drafts:false}") boolean permitirBorradores,
            @Value("${eticadev.legal.allow-demo:false}") boolean permitirDemo,
            @Value("${eticadev.legal.aprobacion.responsable:}") String responsable,
            @Value("${eticadev.legal.aprobacion.domicilio:}") String domicilio,
            @Value("${eticadev.legal.aprobacion.correo-arco:}") String correoArco,
            @Value("${eticadev.legal.aprobacion.proveedores:}") String proveedores,
            @Value("${eticadev.legal.aprobacion.revision-legal-aprobada:false}") boolean revisionLegal) {
        this.environment = environment;
        this.permitirBorradores = permitirBorradores;
        this.permitirDemo = permitirDemo;

        List<String> ausentes = new ArrayList<>();
        if (esVacio(responsable)) ausentes.add("responsable");
        if (esVacio(domicilio)) ausentes.add("domicilio");
        if (esVacio(correoArco)) ausentes.add("correo ARCO");
        if (esVacio(proveedores)) ausentes.add("proveedores");
        if (!revisionLegal) ausentes.add("revisión legal");
        this.faltantes = List.copyOf(ausentes);
        this.aprobacionCompleta = ausentes.isEmpty();
    }

    @PostConstruct
    void verificarConfiguracion() {
        boolean demoRemota = Arrays.asList(environment.getActiveProfiles()).contains("academic-demo");
        if (demoRemota && (esProduccion() || environment.acceptsProfiles("local"))) {
            throw new IllegalStateException("academic-demo no puede combinarse con prod o local.");
        }
        if (demoRemota && (permitirBorradores || !permitirDemo || aprobacionCompleta)) {
            throw new IllegalStateException("academic-demo requiere solo documentos DEMO, sin aprobación de PUBLICADO.");
        }
        if (esProduccion() && (permitirBorradores || permitirDemo)) {
            throw new IllegalStateException(
                    "Configuración inválida: los documentos BORRADOR/DEMO no pueden habilitarse en producción. "
                    + "Retira ETICADEV_ALLOW_DRAFTS y ETICADEV_ALLOW_DEMO.");
        }
        if (esProduccion() && !aprobacionCompleta) {
            // No se registran valores, solo los nombres de lo que falta.
            log.error("Publicación legal BLOQUEADA en producción. Faltan: {}. "
                    + "El registro público y la entrega de documentos como PUBLICADO están deshabilitados.",
                    String.join(", ", faltantes));
        }
    }

    public boolean esProduccion() {
        return Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    public boolean permitirBorradores() {
        return permitirBorradores;
    }

    public boolean permitirDemo() {
        return permitirDemo;
    }

    /** En producción exige acreditación completa; en desarrollo/test no se publica nada al público. */
    public boolean publicacionHabilitada() {
        return !esProduccion() || aprobacionCompleta;
    }

    public List<String> faltantes() {
        return faltantes;
    }

    private static boolean esVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
