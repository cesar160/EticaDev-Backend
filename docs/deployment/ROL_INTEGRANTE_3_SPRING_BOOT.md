# Integrante 3 — Despliegue Spring Boot + Flyway en Railway

## Integración con SQL del Integrante 1

- Las migraciones y seeds **son entregables del I1**. Este rol integra esas migraciones en un JAR y las ejecuta automáticamente por Flyway en el **arranque** de Spring Boot, una sola vez por versión.
- No aplicar `ddl-auto=create` ni `update`; usar `validate` después de Flyway (o `none` sólo con decisión explícita y tests de esquema).
- Si hay incompatibilidad DTO/JPA ↔ SQL, abrir issue/PR con ejemplos específicos, no cambiar SQL de otro compañero sin revisión.
- Groq no interviene en arranque de PostgreSQL; para pruebas del backend puede usarse adaptador fake, con contrato explícito.

## Plantilla de `application-demo.yml`

El ejemplo que acompaña este paquete **no se aplica automáticamente**: adaptarlo al nombre de paquete, profiles y seguridad reales, sin sobrescribir ficheros existentes.

```yaml
server:
  address: 0.0.0.0
  port: ${PORT:8080}

spring:
  datasource:
    url: ${SPRING_DATASOURCE_URL}
    username: ${SPRING_DATASOURCE_USERNAME}
    password: ${SPRING_DATASOURCE_PASSWORD}
  flyway:
    enabled: true
    locations: classpath:db/migration
  jpa:
    hibernate:
      ddl-auto: validate

management:
  endpoints:
    web:
      exposure:
        include: health
```

Añadir `spring-boot-starter-actuator` si realmente se usa `/actuator/health`. Permitir que el healthcheck devuelva 2xx sin autenticación (sólo estado general); proteger rutas de negocio y evitar exposición pública de información sensible en health details.

## Variables Railway

**En el editor de Variables del servicio API** (no en GitHub):

```text
SPRING_DATASOURCE_URL = jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}
SPRING_DATASOURCE_USERNAME = ${{Postgres.PGUSER}}
SPRING_DATASOURCE_PASSWORD = ${{Postgres.PGPASSWORD}}
SPRING_FLYWAY_ENABLED = true
SPRING_JPA_HIBERNATE_DDL_AUTO = validate
SPRING_PROFILES_ACTIVE = demo  # si existe el perfil demo y el bloqueo de uso real
```

`Postgres` es nombre del servicio Railway **de ejemplo**, no dato garantizado. No mostrar en capturas los valores resueltos. El `DATABASE_URL` común de Postgres es una URI, no la URL JDBC del driver Java.

## Lista de pruebas de despliegue

- `./mvnw test` o `mvn test` (según lo existente), incluyendo integración Testcontainers, antes de dar despliegue por exitoso.
- Verificar que las migraciones forman parte del artefacto y que el startup log reporta `Flyway` sin errores.
- Endpoint de salud (`GET /actuator/health`, **sólo si fue configurado**).
- `GET /api/v1/levels` y lecturas del contenido real según OpenAPI y permisos.
- Flujo auth con cuenta ficticia; comparar registros SQL con respuesta API.
- Repetir un arranque para comprobar no duplicación de contenido.
- Probar al menos una evaluación Groq/variante guardada solo cuando el I2 haya entregado ese módulo.

## Precaución especial con documentos legales escolares

No utilizar un perfil `prod` público con documentos jurídicos incompletos. Un documento con `activo=true` en la base de demostración **no equivale a publicación legal**. El modo demo debe usar personas ficticias; separar `DEMO` vs `PUBLICADO` mediante reglas de negocio/migración aprobadas, o controles de despliegue que impidan aceptar registros públicos hasta que existan datos reales del responsable, correo ARCO, proveedores y revisión legal. La documentación **no introduce por sí misma** una columna `estado` nueva en la base: esa modificación requiere una migración del I1 y un PR conjunto.
