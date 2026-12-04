package com.eticadev.legal;

import com.eticadev.integration.PostgresSpringBaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La siembra automatica DEMO de academic-demo es idempotente e integra los dos documentos. */
@ActiveProfiles(value = "academic-demo", inheritProfiles = false)
@TestPropertySource(properties = {
        "eticadev.demo.access-code=codigo-sintetico-para-pruebas-123",
        "groq.api-key="
})
class DemoLegalSeederTest extends PostgresSpringBaseTest {

    @Autowired private DemoLegalSeeder seeder;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void limpiar() {
        // CASCADE alcanza aceptaciones_legales y registros_privacidad, que referencian las versiones.
        jdbc.execute("TRUNCATE TABLE versiones_documentos_legales RESTART IDENTITY CASCADE");
    }

    @Test
    void sembrarEsIdempotenteYSirveAmbosDocumentosDemo() {
        seeder.sembrar();
        seeder.sembrar(); // repetir no debe duplicar ni fallar (ON CONFLICT por id)

        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT tipo_documento, version_documento, contenido, hash_contenido, activo "
                + "FROM versiones_documentos_legales ORDER BY tipo_documento");
        assertEquals(2, filas.size(), "Deben existir exactamente dos documentos DEMO");

        for (Map<String, Object> fila : filas) {
            assertEquals("1.0.0-demo", fila.get("version_documento"));
            assertEquals(Boolean.TRUE, fila.get("activo"));

            String contenido = (String) fila.get("contenido");
            assertTrue(contenido.contains(LegalPublicationConfig.AVISO_DEMO),
                    "El documento servido debe incluir el aviso academico");
            assertEquals(LegalDocumentStatus.DEMO,
                    LegalDocumentIntegrity.estado(contenido, "1.0.0-demo"));
            assertEquals(LegalDocumentIntegrity.sha256(contenido), fila.get("hash_contenido"),
                    "El hash almacenado debe coincidir con el contenido servido");
        }
    }
}
