# Estado real de preparación para Railway — ÉticaDev

Fecha: 2026-11-30. Responsable: Integrante 1 (PostgreSQL). **No se ha creado ningún recurso en Railway, no se han desplegado servicios y no se han usado credenciales reales.** Este documento es un runbook; no certifica un despliegue.

## Respuesta corta

La rama integrada `main` ya contiene **la base de datos v6 y la API Spring Boot del Integrante 3**. Lo que falta es crear el proyecto/entorno en Railway, aprovisionar PostgreSQL, configurar variables reales y verificar el despliegue. El contenido educativo sigue pendiente de aprobación académica y los insumos legales siguen sin validar, así que el despliegue debe ser **demo**, no público.

## Lo que SÍ está listo en `main`

| Ítem | Evidencia |
|---|---|
| 22 tablas + migraciones Flyway V1–V8 | `src/main/resources/db/migration/`. |
| Catálogo oficial v1 (4/16/16/10), 48 pantallas, 4 desafíos, 109 términos | `V8__contenido_educativo_oficial.sql` + `docs/db/CONTENIDO_EDUCATIVO.md`. |
| Carga idempotente y versiones inmutables | Función `cargar_catalogo_educativo_oficial()`; probada dos veces extra. |
| API Spring Boot ejecutable | `EticaDevApplication.java`, `pom.xml` con arranque Spring Boot, perfiles `application.yml`, `application-db.yml` y `application-prod.yml` (SB-01..SB-12). |
| Flyway en arranque, `ddl-auto=validate`, healthcheck | `application-prod.yml` y `SecurityConfig` permiten `/actuator/health`; actuator incluido. |
| Modo demo con control legal | Configuración `eticadev.legal.allow-drafts/allow-demo` y dominios de correo ficticios. |
| Guía del Integrante 3 | `DESPLEGUE_INTEGRANTE3.md` en la raíz del repo. |
| Pruebas PostgreSQL reales del I1 | 27/27 ejecutadas; ver `docs/db/EVIDENCIAS.md`. |
| Pruebas de la rama integrada | `mvn -B test` sobre `main` + este runbook: **98 pruebas, 0 fallos, 0 errores**, con PostgreSQL 16.16 y Spring Boot 3.3.5. Flyway validó 8 migraciones en los contextos de prueba. |

## Lo que SIGUE pendiente

| Pendiente | Responsable | Detalle |
|---|---|---|
| Proyecto y entorno `demo` en Railway | Equipo / I1 | No hay acceso desde este entorno. |
| Servicio PostgreSQL privado | I1 con acceso | `New → Database → PostgreSQL`, mismo proyecto y entorno que la API. Sin Public Networking. |
| Variables reales en la API | I3 | Ver tabla siguiente; **nunca** copiar secretos en chat, GitHub ni capturas. |
| Dominio HTTPS y Health Check Path `/actuator/health` | I3 | Configurar en Settings del servicio backend. |
| Verificación remota | I1 | Ejecutar `VERIFICACION_RAILWAY.sql` y comprobar Flyway en logs. |
| Respaldos | I1 con acceso | Revisar plan, activar respaldo y anotar procedimiento de restauración (sin probar restauración destructiva en demo compartido). |
| Adaptador Groq (`ai/`) | I2 | Hoy las variantes no se generan: evaluaciones/juegos responden 503 controlado cuando no hay variante persistida. |
| Aprobación académica y datos legales | Equipo | 48 pantallas pendientes de revisión; no hay responsable/canal ARCO ni plazos validados. Modo `demo` con usuarios ficticios. |

## Variables: nombres REALES de este repositorio

La guía genérica copiada en esta carpeta usa `SPRING_DATASOURCE_*`. **Ese repo no usa esos nombres**: `application-db.yml` y `application-prod.yml` leen `ETICADEV_DB_*`. No configurar ambos esquemas a la vez.

| Variable en Railway (servicio backend) | Valor / referencia |
|---|---|
| `ETICADEV_DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `ETICADEV_DB_USER` | `${{Postgres.PGUSER}}` |
| `ETICADEV_DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `SPRING_PROFILES_ACTIVE` | `prod` (o `demo` si el equipo define ese perfil; en `main` existe `prod`) |
| `ETICADEV_JWT_SECRET` | Secreto real ≥ 32 bytes, obligatorio en `prod` |
| `ETICADEV_DEMO_EMAIL_DOMAINS` | Dominios ficticios permitidos en demo |
| `GROQ_API_KEY` | Sólo cuando I2 entregue el módulo `ai/` |

Notas:

- `application-prod.yml` usa `server.port: ${PORT:${SERVER_PORT:8080}}`: Railway inyecta `PORT`; no definir `PORT` a mano.
- Las expresiones `${{...}}` son Reference Variables de la UI de Railway, no texto para un `.env`.
- `DATABASE_URL` de Railway es una URI `postgres://...`; el driver Java necesita la forma `jdbc:postgresql://...`.

## Orden de trabajo

1. Confirmar que `main` contiene DB + API (ya verificado) y fusionar el PR de esta rama (`feature/deployment-railway-i1` → `main`).
2. Ejecutar `mvn -B test` sobre `main` integrada y dejar CI en verde.
3. Crear proyecto `eticadev-demo`, entorno `demo`, servicio PostgreSQL privado.
4. Invitar al Integrante 3 al proyecto Railway sin compartir contraseñas.
5. Configurar variables reales por Reference Variables, dominio HTTPS y healthcheck `/actuator/health`.
6. Desplegar; revisar logs de Flyway (V1–V8) y estado `UP`.
7. Ejecutar `docs/deployment/VERIFICACION_RAILWAY.sql`: 8 migraciones, 22 tablas, 4/16/16/10, 48 pantallas, 109 términos, 4 desafíos, 32 reactivos, 16 fuentes, 16 versiones vigentes.
8. Reiniciar la API y repetir consultas: sin duplicados ni pérdida de filas.
9. Guardar evidencias sin secretos y matriz QA (esperado vs. obtenido) en esta carpeta.
10. Revisar respaldos y mantener el modo demo hasta que existan aprobación académica e insumos legales.

## Checklist de aceptación (estado actual)

- [x] Migraciones V1..V8 y seeds idempotentes fusionadas en `main`
- [x] API Spring Boot con Flyway, healthcheck y perfil `prod` en `main`
- [x] Pruebas reales ejecutadas y documentadas (98/98 en la rama integrada)
- [x] Consultas de verificación sin PII adaptadas al SQL real
- [ ] Runbook de I1 fusionado en `main` (PR de esta rama)
- [ ] Proyecto/entorno Railway `demo` y PostgreSQL privado creados
- [ ] Variables reales configuradas por Reference Variables
- [ ] Flyway ejecutado en la BD remota con evidencia de logs
- [ ] Conteos verificados en Railway y estables tras reinicio
- [ ] Dominio HTTPS y healthcheck funcionales
- [ ] Respaldos revisados
- [ ] Adaptador Groq integrado (I2) si se requiere demostrar evaluación
- [ ] Evidencias y matriz QA sin secretos
- [ ] Aprobación académica e insumos legales antes de cualquier modo público

**Regla:** sin acceso a Railway o sin variables reales, no afirmar que se desplegó ni que pasaron pruebas no ejecutadas.
