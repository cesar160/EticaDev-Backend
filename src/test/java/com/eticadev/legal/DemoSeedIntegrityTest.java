package com.eticadev.legal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** GEN-01 / LEG-02: la plantilla DEMO versionada es suficiente y sus hashes son verificables. */
class DemoSeedIntegrityTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Path FUENTE = Path.of("scripts", "fuentes", "documentos_legales_plantilla_demo.json");
    private static final Path SEMILLA = Path.of("scripts", "seed-legal-demo.sql");

    @Test
    void plantillaDemoVersionadaEsAutocontenidaYTodosLosHashesCoinciden() throws Exception {
        assertTrue(Files.exists(FUENTE), "Falta la plantilla DEMO versionada");
        assertTrue(Files.exists(SEMILLA), "Falta el SQL de semilla DEMO");

        JsonNode documentos = JSON.readTree(Files.readString(FUENTE, StandardCharsets.UTF_8)).get("documentos");
        assertEquals(2, documentos.size());

        String semilla = Files.readString(SEMILLA, StandardCharsets.UTF_8);
        Matcher hashesSql = Pattern.compile("'([0-9a-f]{64})'").matcher(semilla);
        assertTrue(hashesSql.find());
        String hashTerminosSql = hashesSql.group(1);
        assertTrue(hashesSql.find());
        String hashPrivacidadSql = hashesSql.group(1);

        for (JsonNode doc : documentos) {
            String tipo = doc.get("tipo_documento").asText();
            String contenido = doc.get("contenido_markdown").asText();
            String declarado = doc.get("hash_contenido_sha256_propuesto").asText();

            assertTrue(tipo.equals("terminos") || tipo.equals("privacidad"));
            assertFalse(LegalDocumentIntegrity.contieneMarcadores(contenido),
                    "El texto DEMO completo no debe contener marcadores [[...]]");
            assertFalse(contenido.contains(LegalPublicationConfig.AVISO_DEMO));
            assertEquals(declarado, sha256(contenido), "El hash declarado del borrador no coincide");

            String contenidoPublicado = "> **" + LegalPublicationConfig.AVISO_DEMO + "**\n\n" + contenido;
            String esperado = "terminos".equals(tipo) ? hashTerminosSql : hashPrivacidadSql;
            assertEquals(esperado, sha256(contenidoPublicado), "El hash del SQL no corresponde al documento " + tipo);
        }
        assertTrue(semilla.contains("1.0.0-demo"));
    }

    private static String sha256(String texto) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
        StringBuilder resultado = new StringBuilder();
        for (byte b : digest) {
            resultado.append(String.format("%02x", b));
        }
        return resultado.toString();
    }
}
