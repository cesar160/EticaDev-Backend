package com.eticadev.legal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Siembra automatica de los documentos DEMO al arrancar en el perfil {@code academic-demo}.
 *
 * <p>Reproduce el mismo SQL versionado en {@code scripts/seed-legal-demo.sql}, incluido en el
 * classpath como {@code legal/seed-legal-demo.sql} (ver {@code pom.xml}). El upsert es idempotente
 * por id fijo ({@code ...0080}/{@code ...0090}) y version {@code 1.0.0-demo}, de modo que un
 * reinicio o un redepliegue no duplican ni fallan. Sin este perfil el componente no se registra,
 * por lo que {@code prod} y {@code local} no se ven afectados.</p>
 */
@Component
@Profile("academic-demo")
public class DemoLegalSeeder implements ApplicationRunner {

    /** Copia de la semilla versionada incluida en el jar (ver recursos de scripts/ en pom.xml). */
    static final String RECURSO = "legal/seed-legal-demo.sql";

    private static final Logger log = LoggerFactory.getLogger(DemoLegalSeeder.class);

    private final JdbcTemplate jdbc;

    public DemoLegalSeeder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        sembrar();
    }

    /** Upsert idempotente de los dos documentos DEMO (ids fijos, version 1.0.0-demo). */
    public void sembrar() {
        jdbc.execute(leerSql());
        log.info("Documentos legales DEMO sembrados automaticamente (perfil academic-demo).");
    }

    private String leerSql() {
        try (InputStream in = new ClassPathResource(RECURSO).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la semilla legal DEMO " + RECURSO, e);
        }
    }
}
