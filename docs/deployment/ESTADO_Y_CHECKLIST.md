# Estado real de preparación para Railway — ÉticaDev

Fecha: 2026-11-30. Responsable: Integrante 1 (PostgreSQL). **No se ha creado ningún recurso en Railway, no se han desplegado servicios y no se han usado credenciales reales.** Esta guía es un runbook; no certifica un despliegue.

## Respuesta corta

**No, todavía no está todo listo para desplegar.** La parte PostgreSQL sí está terminada y probada localmente; faltan la aplicación Spring Boot ejecutable (Integrante 3), la rama de integración acordada, el proyecto/entorno Railway y las variables reales.

## Lo que SÍ está listo (Integrante 1)

| Ítem | Estado | Evidencia |
|---|---|---|
| 22 tablas del modelo v6 | Listo | `V1__…V6__` en `src/main/resources/db/migration/`. |
| 8 migraciones Flyway aplicables en orden | Listo | `V1..V8`; verificado en PostgreSQL 16.16. |
| Contenido educativo oficial v1 | Listo (pendiente de aprobación académica) | `V8__contenido_educativo_oficial.sql`: 4 niveles, 16 lecciones/versiones, 48 pantallas, 4 desafíos, 10 insignias, 109 términos. |
| Carga idempotente | Listo | `ON CONFLICT` + función `cargar_catalogo_educativo_oficial()`; probada dos veces extra. |
| Pruebas PostgreSQL reales | Listo | `mvn -B test` → 27 pruebas, 0 fallos, 0 errores (Testcontainers 2.0.5). |
| Ramas y push | Listo | `feature/database` en `origin`, commits `5f5370d` y `0aa002d`, autores asociados a `cesar160`. |
| Consultas de verificación adaptadas al SQL real | Listo | `VERIFICACION_RAILWAY.sql` (sólo lectura, sin PII). |
| Configuración Flyway base | Listo | `src/main/resources/application-db.yml`; plantilla Railway en `application-demo.yml.example`. |

## Lo que NO está listo (bloquea el despliegue)

| Pendiente | Responsable | Detalle concreto |
|---|---|---|
| Aplicación Spring Boot ejecutable | Integrante 3 | En este repo **no hay ni una clase Java principal**, ni `spring-boot-maven-plugin`, ni `application.yml` base, ni actuator/healthcheck, ni endpoints. `pom.xml` sólo contiene dependencias y el plugin Surefire: empaqueta, pero no produce una API arrancable. |
| Rama de integración | Equipo / I3 | La guía dice PR a `develop` «o rama acordada», pero `origin` sólo tiene `main`. Además el documento escribe `feature/databas` (typo): la rama real es `feature/database`. Hay que decidir el destino antes de abrir/fusionar el PR. |
| CI en verde | Integrante 3 | No hay workflow `.github/workflows/`. Las pruebas se ejecutaron localmente; eso **no** es CI. |
| Proyecto y entorno `demo` en Railway | Responsable del proyecto | Requiere acceso a https://railway.com/dashboard. No disponible desde este entorno. |
| Servicio PostgreSQL privado | Integrante 1 (con acceso) | Crear `+ New → Database → PostgreSQL` en el MISMO proyecto/entorno que la API. |
| Variables de conexión en la API | Integrante 3 | Reference Variables `${{Postgres.PGHOST}}`, etc.; **nunca** copiar contraseñas ni `DATABASE_URL` en texto. |
| Dominio HTTPS y healthcheck de la API | Integrante 3 | Requiere código y configuración del servicio Spring Boot. |
| Respaldos | Integrante 1 (con acceso) | Revisar plan y activar/verificar; una copia no está probada hasta restaurarla en entorno de prueba. |
| Insumos legales y academicos | Equipo | 48 pantallas y 10 insignias están redactadas pero **pendientes de revisión académica**; no hay responsable legal, canal ARCO, textos legales ni plazos validados. Modo `demo` con usuarios ficticios únicamente. |

## Conflictos / precisiones de la guía detectados

1. `ROL_INTEGRANTE_1_POSTGRESQL.md` indica PR de `feature/databas` a `develop`; el repo remoto no tiene `develop` y la rama real es `feature/database`. Definir destino con el equipo.
2. `ROL_INTEGRANTE_1_POSTGRESQL.md` habla de una columna «contenidos»; el SQL real usa `versiones_leccion.concepto`, `ejemplo` y `puntos_clave`. Las consultas de este runbook ya están adaptadas.
3. La guía da por esperado «contenido v1 aprobado»; el paquete dice `pendiente_de_aprobacion_academica_y_publicacion`. No afirmar aprobación en evidencias.
4. No existe `railway` CLI ni `psql` en esta máquina; los pasos de conexión quedan documentados, no ejecutados.

## Orden de trabajo recomendado

### A. Antes de tocar Railway

1. Acordar rama de integración (`develop` nueva o `main` actual) y abrir/actualizar el PR desde `feature/database`.
2. Que el Integrante 3 complete el servicio Spring Boot en esa rama: clase principal, `spring-boot-maven-plugin`, `server.address=0.0.0.0`, `server.port=${PORT:8080}`, Flyway habilitado al arrancar, `ddl-auto=validate`, actuator/health, perfiles `demo` y contrato `/api/v1`.
3. Ejecutar `mvn test` sobre la rama integrada y confirmar CI en verde.
4. Verificar compatibilidad de versión de PostgreSQL: local se probó con **16.16**; confirmar la versión que ofrece Railway antes de desplegar.

### B. Integrante 1 — PostgreSQL en Railway

5. `railway login` → crear/abrir proyecto `eticadev-demo` → entorno `demo`.
6. `+ New → Database → PostgreSQL`; renombrar servicio a `Postgres` si se usan las referencias de la guía; mantenerlo **privado** (sin Public Networking).
7. Revisar Variables generadas por Railway (`PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD`, `PGDATABASE`, `DATABASE_URL`) sin mostrarlas en capturas.
8. Invitar al Integrante 3 al proyecto por el mecanismo oficial de Railway, sin enviar contraseñas por chat.
9. Revisar/activar respaldos del volumen; hacer uno manual antes de cambios destructivos.

### C. Integrante 3 — API en Railway

10. `+ New → GitHub Repo` → mismo proyecto y entorno → rama acordada → Root Directory `/` (el `pom.xml` está en la raíz).
11. Configurar Variables con **Reference Variables** (no valores copiados):
    - `SPRING_DATASOURCE_URL = jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}`
    - `SPRING_DATASOURCE_USERNAME = ${{Postgres.PGUSER}}`
    - `SPRING_DATASOURCE_PASSWORD = ${{Postgres.PGPASSWORD}}`
    - `SPRING_FLYWAY_ENABLED = true`
    - `SPRING_JPA_HIBERNATE_DDL_AUTO = validate`
    - `SPRING_PROFILES_ACTIVE = demo` (sólo si el perfil existe)
    - `GROQ_API_KEY` como secreto real **sólo** cuando el módulo `ai/` lo requiera.
12. Healthcheck path real (p. ej. `/actuator/health`), Public Networking **sólo** para la API, URL HTTPS para Android/Web.

### D. Verificación posterior (con acceso autorizado)

13. `railway login` → `railway link` → `railway connect postgres`.
14. Ejecutar `docs/deployment/VERIFICACION_RAILWAY.sql`. Esperado: 8 migraciones `success=true`, 22 tablas, 4/16/16/10, 48 pantallas, 109 términos, 4 desafíos, 32 reactivos, 16 fuentes y 16 lecciones con versión vigente válida.
15. Reiniciar la API y repetir las consultas: no debe duplicar contenido ni borrar filas.
16. Guardar capturas sin secretos y una matriz QA con resultado esperado vs. obtenido en `docs/deployment/`.

## Checklist de aceptación (estado actual)

- [x] Migraciones Flyway V1..V8 y seeds idempotentes en el repositorio
- [x] Pruebas reales ejecutadas y documentadas (27/27)
- [x] Consultas de verificación sin PII adaptadas al SQL real
- [ ] PR aprobado y fusionado en rama de integración acordada
- [ ] Backend Spring Boot arrancable con healthcheck en esa rama
- [ ] Proyecto/entorno Railway `demo` y PostgreSQL privado creados
- [ ] API conectada por Reference Variables, sin credenciales copiadas
- [ ] Flyway ejecutado en la BD remota (evidencia real de logs)
- [ ] Conteos verificados en Railway con `VERIFICACION_RAILWAY.sql`
- [ ] Reinicio de API sin duplicados
- [ ] Respaldos revisados
- [ ] Evidencias y matriz QA sin secretos
- [ ] Aprobación académica y datos legales antes de cualquier modo público

**Regla:** si no hay acceso a Railway o faltan variables reales, no afirmar que se desplegó ni que pasaron pruebas no ejecutadas.
