package com.eticadev.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Infraestructura de pruebas de integracion del Integrante 3:
 * contexto Spring real sobre PostgreSQL 16 (Testcontainers) con las migraciones Flyway del Integrante 1.
 * Las credenciales son efimeras, generadas por Testcontainers; nunca credenciales reales.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgresSpringBaseTest {

    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16").withDatabaseName("eticadev_integration");

    // Spring resuelve @DynamicPropertySource durante la creacion del contexto, antes de los callbacks
    // de JUnit: el contenedor debe estar arrancado en cuanto se carga esta clase.
    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }
}
