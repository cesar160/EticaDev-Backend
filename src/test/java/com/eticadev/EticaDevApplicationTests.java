package com.eticadev;

import com.eticadev.integration.PostgresSpringBaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SB-01: el arranque real de la aplicacion y el esquema v6 quedan verificados. */
class EticaDevApplicationTests extends PostgresSpringBaseTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

    @Test
    void contextoArrancaConSeguridadFlywayYJpa() {
        assertNotNull(context.getBean(EticaDevApplication.class));
        assertNotNull(context.getBean("securityFilterChain"));
        assertNotNull(jdbcTemplate);
    }

    @Test
    void flywayCreaLas22TablasDelModeloV6() {
        Integer tablas = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                        + "AND table_name <> 'flyway_schema_history'", Integer.class);
        assertEquals(22, tablas);
        Integer version = jdbcTemplate.queryForObject(
                "SELECT max(installed_rank) FROM flyway_schema_history WHERE success = true", Integer.class);
        assertTrue(version != null && version >= 8, "Deben estar aplicadas las migraciones V1..V8");
    }

    @Test
    void relojInyectadoEsUtc() {
        assertEquals(ZoneOffset.UTC, clock.getZone());
    }
}
