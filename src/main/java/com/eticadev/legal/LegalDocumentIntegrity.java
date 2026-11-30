package com.eticadev.legal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Pattern;

/**
 * Verificacion de integridad de los textos legales (contrato 06, reglas 6 y 20).
 *
 * <p>Un documento es publicable solo si su contenido no contiene marcadores de trabajo
 * {@code [[...]]} y su hash SHA-256 coincide con el texto. El paquete v1.0 entregado esta
 * en estado BORRADOR: ambos textos tienen marcadores, por lo que nunca debe activarse
 * en produccion. Esta clase no modifica ni publica nada: solo permite comprobar las
 * condiciones antes de sembrar/aprobar una version.</p>
 */
public final class LegalDocumentIntegrity {

    private static final Pattern MARCADOR = Pattern.compile("\\[\\[.*?\\]\\]", Pattern.DOTALL);
    private static final String DRAFT_SUFFIX = "-draft";
    private static final String DEMO_SUFFIX = "-demo";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private LegalDocumentIntegrity() {
    }

    /** Detecta marcadores pendientes de sustituir, por ejemplo {@code [[CORREO ARCO REAL]]}. */
    public static boolean contieneMarcadores(String contenido) {
        return contenido != null && MARCADOR.matcher(contenido).find();
    }

    /** Un borrador se reconoce por marcadores o por el sufijo de version acordado con el paquete legal. */
    public static boolean esBorrador(String contenido, String versionDocumento) {
        return estado(contenido, versionDocumento) == LegalDocumentStatus.BORRADOR;
    }

    /**
     * Clasifica el documento. El sufijo {@code -demo} tiene prioridad: el ejemplo académico
     * conserva marcadores ilustrativos, pero no es un borrador sin más, es una demostración.
     */
    public static LegalDocumentStatus estado(String contenido, String versionDocumento) {
        String version = versionDocumento == null ? "" : versionDocumento.trim().toLowerCase();
        if (version.endsWith(DEMO_SUFFIX)) {
            return LegalDocumentStatus.DEMO;
        }
        if (version.endsWith(DRAFT_SUFFIX) || contieneMarcadores(contenido)) {
            return LegalDocumentStatus.BORRADOR;
        }
        return LegalDocumentStatus.PUBLICADO;
    }

    /** SHA-256 del contenido, en hexadecimal minusculo. */
    public static String sha256(String contenido) {
        if (contenido == null) {
            throw new IllegalArgumentException("El contenido no puede ser nulo.");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(contenido.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(HEX[(b >> 4) & 0x0f]).append(HEX[b & 0x0f]);
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en esta JVM.", e);
        }
    }

    public static boolean hashCoincide(String contenido, String hashDeclarado) {
        if (hashDeclarado == null || contenido == null) {
            return false;
        }
        return hashDeclarado.equalsIgnoreCase(sha256(contenido));
    }
}
