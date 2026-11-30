package com.eticadev.legal;

/**
 * Clasificación del texto legal, independiente de {@code activo}.
 *
 * <ul>
 *   <li>{@code BORRADOR}: texto de trabajo con marcadores {@code [[...]]} o versión {@code -draft}.
 *       Nunca se sirve a clientes salvo control explícito de desarrollo.</li>
 *   <li>{@code DEMO}: ejemplo académico con aviso visible, versión {@code -demo}. Solo desarrollo.</li>
 *   <li>{@code PUBLICADO}: texto aprobado, sin marcadores. En producción exige la configuración
 *       de aprobación completa (responsable, domicilio, correo ARCO, proveedores y revisión legal).</li>
 * </ul>
 */
public enum LegalDocumentStatus {
    BORRADOR,
    DEMO,
    PUBLICADO
}
