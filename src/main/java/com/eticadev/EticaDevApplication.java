package com.eticadev;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/**
 * Punto de entrada de la API unica de EticaDev (Android y Web).
 * Las migraciones Flyway del Integrante 1 se consumen desde classpath:db/migration.
 * Se excluye el usuario en memoria por defecto: la autenticacion es JWT (SB-03) y
 * esa configuracion imprime una contraseña generada en los logs.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class EticaDevApplication {

    public static void main(String[] args) {
        SpringApplication.run(EticaDevApplication.class, args);
    }
}
