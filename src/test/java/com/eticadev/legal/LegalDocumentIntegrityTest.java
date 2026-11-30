package com.eticadev.legal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contrato 06, regla 6: sin marcadores y hash SHA-256 verificable antes de publicar. */
class LegalDocumentIntegrityTest {

    @Test
    void detectaMarcadoresDeTrabajo() {
        assertTrue(LegalDocumentIntegrity.contieneMarcadores("Correo: [[CORREO ARCO REAL]]"));
        assertTrue(LegalDocumentIntegrity.contieneMarcadores("[[NOMBRE]]\ny [[DOMICILIO]]"));
        assertFalse(LegalDocumentIntegrity.contieneMarcadores("Texto aprobado sin marcadores."));
        assertFalse(LegalDocumentIntegrity.contieneMarcadores(null));
    }

    @Test
    void reconoceBorradorPorMarcadorOSufijoDeVersion() {
        assertTrue(LegalDocumentIntegrity.esBorrador("[[CORREO]]", "1.0.0"));
        assertTrue(LegalDocumentIntegrity.esBorrador("Texto limpio", "1.0.0-DRAFT"));
        assertTrue(LegalDocumentIntegrity.esBorrador("Texto limpio", "1.0.0-draft"));
        assertFalse(LegalDocumentIntegrity.esBorrador("Texto aprobado", "v2"));
        assertFalse(LegalDocumentIntegrity.esBorrador(null, null));
    }

    @Test
    void clasificaBorradorDemoYPublicado() {
        assertEquals(LegalDocumentStatus.BORRADOR,
                LegalDocumentIntegrity.estado("Texto [[NOMBRE]]", "1.0.0"));
        assertEquals(LegalDocumentStatus.BORRADOR,
                LegalDocumentIntegrity.estado("Texto limpio", "1.0.0-draft"));
        // El sufijo -demo tiene prioridad aunque el texto conserve marcadores ilustrativos.
        assertEquals(LegalDocumentStatus.DEMO,
                LegalDocumentIntegrity.estado("Texto [[CORREO]]", "1.0.0-demo"));
        assertEquals(LegalDocumentStatus.PUBLICADO,
                LegalDocumentIntegrity.estado("Texto aprobado sin marcadores", "v2"));
    }

    @Test
    void sha256CoincideConElTextoPublicado() {
        String contenido = "Términos y Condiciones de ÉticaDev\n Última actualización: 29/11/2026.";
        String hash = LegalDocumentIntegrity.sha256(contenido);

        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertTrue(LegalDocumentIntegrity.hashCoincide(contenido, hash));
        assertTrue(LegalDocumentIntegrity.hashCoincide(contenido, hash.toUpperCase()));
        assertFalse(LegalDocumentIntegrity.hashCoincide(contenido + " ", hash));
        assertFalse(LegalDocumentIntegrity.hashCoincide(contenido, null));
    }
}
