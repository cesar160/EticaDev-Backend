package com.eticadev.auth;

import com.eticadev.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AcademicDemoAccessTest {
    @Test
    void codigoObligatorioSoloEnDemoRemota() {
        MockEnvironment demo = new MockEnvironment();
        demo.setActiveProfiles("academic-demo");
        assertThrows(IllegalStateException.class,
                new AcademicDemoAccess(demo, true, "")::validarConfiguracion);
        AcademicDemoAccess acceso = new AcademicDemoAccess(demo, true, "codigo-sintetico-para-pruebas-123");
        acceso.validarConfiguracion();
        assertThrows(ApiException.class, () -> acceso.exigir(null));
        assertThrows(ApiException.class, () -> acceso.exigir("otro"));
        assertDoesNotThrow(() -> acceso.exigir("codigo-sintetico-para-pruebas-123"));
    }

    @Test
    void codigoDesactivadoNoExigeNadaEnDemoRemota() {
        MockEnvironment demo = new MockEnvironment();
        demo.setActiveProfiles("academic-demo");
        AcademicDemoAccess acceso = new AcademicDemoAccess(demo, false, "");
        assertDoesNotThrow(acceso::validarConfiguracion);
        assertDoesNotThrow(() -> acceso.exigir(null));
        assertDoesNotThrow(() -> acceso.exigir("cualquier-cosa"));
    }

    @Test
    void registroNormalNoExigeCodigoDemo() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        AcademicDemoAccess acceso = new AcademicDemoAccess(prod, true, "");
        assertDoesNotThrow(acceso::validarConfiguracion);
        assertDoesNotThrow(() -> acceso.exigir(null));
    }
}
