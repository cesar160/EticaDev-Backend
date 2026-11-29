package com.eticadev.db;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class EnergiaRepasoTest extends PostgresBaseTest {

    @Test
    void energiaFueraDe0A4EsRechazada() throws SQLException {
        UUID usuario = crearUsuario();
        assertSqlState("23514", "UPDATE estado_energia SET energia_actual = 5 WHERE usuario_id = ?", usuario);
        assertSqlState("23514", "UPDATE estado_energia SET energia_actual = -1 WHERE usuario_id = ?", usuario);
    }

    @Test
    void recargaDiferidaSumaUnaEnergiaCadaSeisHorasYTopaEnCuatro() throws SQLException {
        UUID usuario = crearUsuario();

        exec("UPDATE estado_energia SET energia_actual = 2, proxima_recarga_en = now() - interval '7 hours' "
                + "WHERE usuario_id = ?", usuario);
        int energia = 0;
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(
                "SELECT energia_actual FROM recargar_energia(?)")) {
            ps.setObject(1, usuario);
            try (var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                energia = rs.getInt(1);
            }
        }
        assertEquals(4, energia, "2 + 2 recargas (7 h / 6 h) limitadas a 4");
        assertEquals(1L, countLong(
                "SELECT count(*) FROM estado_energia WHERE usuario_id = ? AND proxima_recarga_en IS NULL", usuario),
                "Al llegar al tope de 4 no queda próxima recarga");

        exec("UPDATE estado_energia SET energia_actual = 1, proxima_recarga_en = now() - interval '7 hours' "
                + "WHERE usuario_id = ?", usuario);
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(
                "SELECT energia_actual FROM recargar_energia(?)")) {
            ps.setObject(1, usuario);
            try (var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(3, rs.getInt(1));
            }
        }
        assertEquals(1L, countLong(
                "SELECT count(*) FROM estado_energia WHERE usuario_id = ? "
                        + "AND energia_actual = 3 AND proxima_recarga_en > now()", usuario));
    }

    @Test
    void descuentosConcurrentesConVersionOptimistaNoBajanDeCero() throws Exception {
        UUID usuario = crearUsuario();
        exec("UPDATE estado_energia SET energia_actual = 1, version_optimista = 0, "
                + "proxima_recarga_en = now() + interval '6 hours' WHERE usuario_id = ?", usuario);

        int versionInicial = (int) countLong("SELECT version_optimista FROM estado_energia WHERE usuario_id = ?", usuario);
        int hilos = 8;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch inicio = new CountDownLatch(1);
        AtomicInteger exitos = new AtomicInteger();
        List<Future<?>> futures = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < hilos; i++) {
                futures.add(pool.submit(() -> {
                    inicio.await();
                    try (Connection c = DriverManager.getConnection(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                         PreparedStatement ps = c.prepareStatement(
                                 "UPDATE estado_energia SET energia_actual = energia_actual - 1, "
                                         + "version_optimista = version_optimista + 1 "
                                         + "WHERE usuario_id = ? AND energia_actual > 0 AND version_optimista = ?")) {
                        ps.setObject(1, usuario);
                        ps.setInt(2, versionInicial);
                        if (ps.executeUpdate() == 1) {
                            exitos.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            inicio.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, exitos.get(), "Sólo una actualización debía ganar la carrera");
        assertEquals(0L, countLong("SELECT energia_actual FROM estado_energia WHERE usuario_id = ?", usuario));
        assertEquals(1L, countLong("SELECT version_optimista FROM estado_energia WHERE usuario_id = ?", usuario));
    }

    @Test
    void repasoUsaVarianteDeRepasoExpiraSinGastarEnergiaYConservaEstado() throws SQLException {
        UUID usuario = crearUsuario();
        LeccionFixture leccion = crearLeccion(NIVEL_1, 1);
        UUID varianteLeccion = crearVarianteLeccion(leccion.id());

        assertSqlState("23514",
                "INSERT INTO sesiones_repaso (id, usuario_id, variante_id, tipo_juego, modo, estado, "
                        + "fecha_expiracion, estado_juego) "
                        + "VALUES (?, ?, ?, 'quiz', 'general', 'activa', now() + interval '30 minutes', '{}'::jsonb)",
                UUID.randomUUID(), usuario, varianteLeccion);

        UUID varianteRepaso = crearVarianteRepaso("quiz");
        UUID sesion = crearSesionRepaso(usuario, varianteRepaso, "quiz", "general", null);
        assertEquals(4L, countLong("SELECT energia_actual FROM estado_energia WHERE usuario_id = ?", usuario));

        exec("UPDATE sesiones_repaso SET estado = 'expirada', "
                + "fecha_creacion = now() - interval '40 minutes', "
                + "fecha_expiracion = now() - interval '10 minutes' WHERE id = ?", sesion);

        assertEquals("expirada", queryString("SELECT estado FROM sesiones_repaso WHERE id = ?", sesion));
        assertEquals("0", queryString("SELECT estado_juego->>'errores' FROM sesiones_repaso WHERE id = ?", sesion));
        assertEquals(0L, countLong(
                "SELECT jsonb_array_length(estado_juego->'letras') FROM sesiones_repaso WHERE id = ?", sesion));
        assertEquals(4L, countLong("SELECT energia_actual FROM estado_energia WHERE usuario_id = ?", usuario));
        assertEquals(0L, countLong("SELECT count(*) FROM eventos_xp WHERE usuario_id = ?", usuario));

        UUID varianteAhorcado = crearVarianteRepaso("ahorcado");
        assertSqlState("23514",
                "INSERT INTO sesiones_repaso (id, usuario_id, variante_id, tipo_juego, modo, estado, "
                        + "fecha_expiracion, estado_juego) "
                        + "VALUES (?, ?, ?, 'sopa_letras', 'general', 'activa', now() + interval '30 minutes', '{}'::jsonb)",
                UUID.randomUUID(), usuario, varianteAhorcado);
    }
}
