package com.eticadev.legal;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regla 6: en producción se bloquea la activación si falta cualquier dato de aprobación. */
class LegalPublicationConfigTest {

    @Test
    void produccionSinAprobacionBloqueaLaActivacion() {
        LegalPublicationConfig config = config("prod", false, false, "", "", "", "", false);

        assertTrue(config.esProduccion());
        assertFalse(config.publicacionHabilitada());
        assertEquals(5, config.faltantes().size());
        assertTrue(config.faltantes().containsAll(
                java.util.List.of("responsable", "domicilio", "correo ARCO", "proveedores", "revisión legal")));
    }

    @Test
    void produccionConAprobacionCompletaPermitePublicar() {
        LegalPublicationConfig config = config("prod", false, false,
                "Responsable real", "Domicilio real", "arco@real.mx", "Railway / Vercel", true);

        assertTrue(config.publicacionHabilitada());
        assertTrue(config.faltantes().isEmpty());
    }

    @Test
    void desarrolloNoRequiereAprobacionPeroNuncaActivaModosDeEjemploEnProduccion() {
        LegalPublicationConfig local = config("local", false, true, "", "", "", "", false);
        assertTrue(local.permitirDemo());
        assertTrue(local.publicacionHabilitada());

        LegalPublicationConfig malConfigurado = config("prod", false, true,
                "Responsable real", "Domicilio real", "arco@real.mx", "Railway / Vercel", true);
        assertThrows(IllegalStateException.class, malConfigurado::verificarConfiguracion);
    }

    @Test
    void demoRemotaNoAceptaBorradoresAprobacionFalsaNiPerfilesMezclados() {
        LegalPublicationConfig valida = config("academic-demo", false, true, "", "", "", "", false);
        valida.verificarConfiguracion();
        assertTrue(valida.permitirDemo());
        assertFalse(valida.permitirBorradores());

        assertThrows(IllegalStateException.class,
                config("academic-demo", true, true, "", "", "", "", false)::verificarConfiguracion);
        assertThrows(IllegalStateException.class,
                config("academic-demo", false, false, "", "", "", "", false)::verificarConfiguracion);
        assertThrows(IllegalStateException.class,
                config("academic-demo", false, true, "R", "D", "C", "P", true)::verificarConfiguracion);
        assertThrows(IllegalStateException.class,
                config("prod,academic-demo", false, true, "", "", "", "", false)::verificarConfiguracion);
    }

    private LegalPublicationConfig config(String perfil, boolean drafts, boolean demo,
                                          String responsable, String domicilio, String correo,
                                          String proveedores, boolean revision) {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfil.split(","));
        return new LegalPublicationConfig(entorno, drafts, demo, responsable, domicilio, correo,
                proveedores, revision);
    }
}
