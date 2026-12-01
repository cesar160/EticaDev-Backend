# ÉticaDev · Despliegue en Railway (guía compartida I1 + I3)

**Versión:** 1.0 · 30/11/2026  
**Alcance:** despliegue de demostración académica, no publicación pública con datos personales reales.  
**Fuente oficial del esquema:** migraciones Flyway que hayan sido ejecutadas y verificadas en el repositorio del backend; el DBML v6 (22 tablas) es contrato de referencia, no sustituye SQL real.

## 0. Responsabilidades y arquitectura

| Integrante | Responsable de | No debe hacer sin coordinación |
| --- | --- | --- |
| **1 — PostgreSQL y Android** | Aprobar/entregar migraciones Flyway, seeds idempotentes del curso, crear servicio PostgreSQL en el proyecto Railway y verificar tablas/datos, respaldos, documentación de evidencias. | Modificar servicios Java ajenos ni publicar credenciales. |
| **3 — Spring Boot** | Crear servicio de API desde GitHub en el MISMO proyecto+entorno Railway, configurar variables referenciando PostgreSQL, ejecutar Flyway al arrancar Spring Boot, configurar puerto, healthcheck, API pública y pruebas. | Editar migraciones I1 o Groq `ai/` I2 sin PR. |
| **2 — Groq y Web** | Entregar el adaptador `ai/` integrado en backend, su variable secreta de Groq cuando aplique; publicar Web separada en Vercel y apuntarla a URL de la API. | Conectar directamente Web a PostgreSQL o exponer la API key de Groq. |

```
Android (APK) ----HTTPS----> Spring Boot (Railway) <-- red privada --> PostgreSQL (Railway)
Web (Vercel) -----HTTPS---->        |
                                   +----> Groq API (solo servidor, si se requiere generar)
```

**No hay un servicio Railway de Groq separado.** La integración Groq vive como paquete Java en Spring Boot. **No hay conexión directa de Android/Web a PostgreSQL.**

## 1. Antes de crear servicios

1. Verificar que el repositorio backend real exista y tenga Java/Spring Boot ejecutable, `pom.xml` o `build.gradle`, migraciones `src/main/resources/db/migration/` y tests. No asumir que los repositorios están creados ni que los PR están fusionados.
2. Verificar que la rama de integración (por ejemplo `develop`) contiene la PR aprobada del I1 (posiblemente `feature/databas`) y el código del I3; no desplegar una rama que no contenga ambos.
3. Probar desde una base vacía compatible con PostgreSQL 16: migraciones aplicadas en orden sin fallos, datos iniciales cargados y repetición sin duplicados.
4. Definir un solo **entorno `demo`** con datos ficticios. Evitar usuarios reales mientras faltan responsable, contacto ARCO y avisos jurídicamente listos.
5. No pegar contraseñas, URL de base con secretos ni API keys en GitHub, chats públicos, capturas, logs o archivos de documentación.

## 2. I1 — Crear PostgreSQL en Railway

1. Acceder a https://railway.com/dashboard y crear `New Project` (o abrir el proyecto compartido acordado), por ejemplo `eticadev-demo`.
2. En el canvas, **+ New → Database → PostgreSQL**. Dejar que Railway aprovisione el servicio y su volumen.
3. Renombrar el servicio a `Postgres` si se usarán exactamente las referencias de variables indicadas abajo; si recibe otro nombre, sustituirlo en todas ellas.
4. Comprobar en **Variables** que el servicio expone `PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD`, `PGDATABASE`, `DATABASE_URL` (el nombre preciso y valor los genera Railway).
5. Mantener PostgreSQL **privado**. No habilitar Public Networking/TCP Proxy para el uso normal de Spring Boot.
6. En la sección de backups del servicio/volumen, revisar disponibilidad y activar respaldos si lo permite el plan; como mínimo realizar uno manual antes de cambios destructivos. Registrar en el reporte si se configuró y probó restauración.
7. Compartir acceso al proyecto o invitar al Integrante 3 por el mecanismo oficial de Railway. **No compartir contraseñas por mensajería**.

**Nota:** aprovisionar PostgreSQL no crea automáticamente las 22 tablas. **Flyway las crea** en el arranque del backend luego de que I1 incorpore sus SQL al repositorio integrado.

## 3. I3 — Crear el servicio Spring Boot

1. En el MISMO proyecto y entorno Railway, hacer **+ New → GitHub Repo** y seleccionar el repositorio real `EticaDev-Backend` (o nombre que finalmente tenga).
2. Establecer la rama de despliegue aprobada por el equipo. Si `pom.xml` vive en una subcarpeta `backend/`, establecer `Settings → Root Directory` a `/backend`; si está en raíz, no cambiarlo.
3. Dejar que Railway detecte Java/Maven/Gradle; verificar el build. Si requiere `Dockerfile` o un Start Command personalizado, usar el comando real del proyecto, no una suposición.
4. Confirmar que Spring Boot escucha en `0.0.0.0` y `PORT` de Railway (ejemplo `server.port=${PORT:8080}`).
5. En **Variables** del servicio Spring Boot usar **Reference Variables** del servicio PostgreSQL, sin copiar sus credenciales manualmente:

| Variable en backend | Valor de referencia a colocar en la UI de Railway |
| --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `SPRING_DATASOURCE_USERNAME` | `${{Postgres.PGUSER}}` |
| `SPRING_DATASOURCE_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `SPRING_PROFILES_ACTIVE` | `demo` (solo si el perfil `demo` ya existe en el código) |
| `SPRING_FLYWAY_ENABLED` | `true` |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `validate` |
| `GROQ_API_KEY` | Variable **secreta** real cuando el módulo del I2 la requiera; nunca agregar una clave de ejemplo pública. |

**Importante:** las expresiones `${{...}}` son **sintaxis de referencia de Railway en la interfaz del servicio**, NO expresiones para copiar directamente a un `.env` de shell. Cambiar `Postgres` si el nombre del servicio es distinto. Railway entrega `DATABASE_URL` como URI PostgreSQL, pero **Spring JDBC necesita una URL `jdbc:postgresql://...`**, por eso construimos la URL con `PGHOST/PGPORT/PGDATABASE`.

6. Revisar en código la configuración Spring (ver plantilla segura del kit): no desactivar `Flyway`, no habilitar `ddl-auto=create/update` y no intentar aplicar migraciones durante la fase `build`.
7. Configurar un endpoint de salud real (por ejemplo `/actuator/health` si se agrega `spring-boot-starter-actuator` y Security permite acceso de salud). Poner exactamente ese endpoint en `Settings → Healthcheck Path`; configurar acceso mínimo, sin exponer detalles internos.
8. Desplegar cambios pendientes del canvas. Revisar **Deploy Logs** y confirmar que Flyway aplicó las migraciones y la aplicación inició con éxito. Railway requiere que el backend exponga su puerto correctamente.
9. Activar **Public Networking** solamente para la API Spring Boot y obtener la URL HTTPS de servicio. No publicar la URL del servicio PostgreSQL.
10. Configurar URL de API en Android y Web (Vercel) de acuerdo con contrato OpenAPI (`/api/v1`) y el BFF/cookies Web si están implementados.

## 4. I1 — Verificar la base realmente desplegada

Con `railway` CLI vinculada al proyecto/entorno y el cliente `psql` disponible:

```bash
railway login
railway link
railway connect postgres
```

Si el servicio se llama distinto de `postgres`, elegirlo en el selector CLI o sustituir el nombre. El comando puede conectarse mediante túnel SSH incluso cuando PostgreSQL no tiene proxy público. Para una herramienta gráfica:

```bash
railway connect postgres --tunnel-only
```

Usar el host y puerto temporales informados por CLI, sin fotografiar datos de conexión. Como alternativa, usar la vista Database del panel Railway según los permisos disponibles.

Consultas de verificación **solo lectura**:

```sql
SELECT version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;

SELECT count(*) AS niveles FROM niveles;
SELECT count(*) AS lecciones FROM lecciones;
SELECT count(*) AS versiones_de_leccion FROM versiones_leccion;
SELECT count(*) AS insignias FROM insignias;

SELECT table_name
FROM information_schema.tables
WHERE table_schema='public' AND table_type='BASE TABLE'
ORDER BY table_name;
```

**Valores esperados una vez cargados los seeds aprobados**: cuatro niveles, dieciséis lecciones, dieciséis versiones iniciales y diez insignias. Las 48 pantallas se almacenan como contenido estructurado en versiones de lección; **no significa necesariamente 48 filas en una tabla llamada pantallas**. Si los scripts realmente utilizan nombres de tablas o esquemas distintos a los del DBML, adaptar consultas después de revisar SQL real; no afirmar conteos no verificados. `flyway_schema_history` no es tabla de negocio.

## 5. Pruebas de extremo a extremo y demostración

Realizar en entorno `demo` con cuentas ficticias, y registrar resultado real:

1. Backend arranca y healthcheck devuelve HTTP 2xx. Capturar estado de Railway sin secretos.
2. Flyway history muestra las migraciones aplicadas en orden y `success=true`.
3. API de catálogo responde cuatro niveles, dieciséis lecciones y contenido de una versión vigente.
4. Registro ficticio y login, perfiles sin datos reales.
5. Iniciar evaluación, recuperar variante de Groq/prevalidada, completar un intento y verificar en PostgreSQL progreso y XP. No demostrar flujo si el módulo aún no está integrado.
6. Reprobar una actividad válida: energía -1; mostrar antes/después. Iniciar repaso: no consume energía.
7. Reiniciar el servicio Spring Boot y confirmar que la BD conserva los datos; esto NO prueba por sí mismo recuperación de backup.
8. Documentar fallos encontrados, pruebas no ejecutadas y dependencias pendientes por separado.

**Evidencias del profesor**: captura del canvas Railway (Postgres + Spring Boot), despliegue sano, Flyway/aplicación en logs sin datos privados, resultados agregados SQL y capturas reales de Android/Web; agregar una matriz de QA con resultado esperado vs. obtenido.

## 6. Precauciones y errores frecuentes

- **La app no inicia / connection refused:** revisar que Postgres y API estén en mismo proyecto+entorno, host/puerto de referencia, DNS privado, migraciones y el estado del servicio.
- **`jdbc` inválido:** no poner `postgres://...` o `postgresql://...` de `DATABASE_URL` directamente en `SPRING_DATASOURCE_URL`; usar la forma `jdbc:postgresql://...`.
- **Flyway checksum mismatch:** no editar migraciones ya aplicadas; proponer nueva migración en PR del I1. No usar `flyway repair`, `clean`, `baseline` o `DROP` para ocultar discrepancias sin respaldo y revisión explícitos.
- **Seed duplicada:** migraciones/scripting idempotentes; si versión o checksum cambia, tratarlo como migración nueva. No borrar catálogos de producción para recargar contenido.
- **Healthcheck 401 o 503:** abrir el endpoint de salud con permisos mínimos y verificar `PORT`, `0.0.0.0`, Java logs.
- **Sin migraciones nuevas:** revisar que los SQL estén presentes en el JAR bajo `db/migration`, que Flyway esté habilitado y el esquema destino sea el previsto.
- **Documentos DEMO:** `activo=true` en BD demo **no prueba aprobación jurídica**. Datos legales sin validar y marcadores `[[...]]` no deben publicarse como oficiales. Mantener registros ficticios, acceso limitado y controles de modo demo.
- **Credenciales:** secretos solo en Railway Variables; no imprimir variables completas ni revelar `DATABASE_URL`, passwords o API key.
- **Disponibilidad y costo:** un proyecto escolar también consume cuotas; revisar el plan y las políticas actuales de Railway. No prometer 24/7 gratuito.
- **Respaldo y restauración:** una copia no está comprobada hasta que se realiza una restauración controlada en un entorno de prueba.

## 7. Checklist conjunto de aceptación

- [ ] Proyecto y entorno demo acordados; servicio PostgreSQL privado activo
- [ ] Migraciones de I1 aprobadas y presentes en el commit de despliegue
- [ ] Backend enlaza con PostgreSQL por referencias privadas, sin credenciales copiadas
- [ ] Flyway arranca, aplica migraciones y reejecuta sin duplicarlas
- [ ] Datos educativos y catálogos cargados, comprobados mediante SQL
- [ ] `ddl-auto=validate`, sin auto recreación del esquema
- [ ] Servicio Spring Boot con dominio HTTPS y healthcheck funcional
- [ ] API de catálogo y autenticación probadas contra la BD de demo
- [ ] Pruebas de intentos, energía y XP cuando estén integradas
- [ ] Capturas de prueba sin secretos y matriz QA con resultados reales
- [ ] Respaldos revisados; sin despliegue público con documentos legales incompletos

## 8. Referencias oficiales revisadas (Railway, 30/11/2026)

- PostgreSQL: https://docs.railway.com/databases/postgresql
- Variables y referencias: https://docs.railway.com/variables
- Redes privadas: https://docs.railway.com/networking/private-networking
- Despliegue GitHub / inicio: https://docs.railway.com/quick-start
- Monorepo y Root Directory: https://docs.railway.com/deployments/monorepo
- Healthchecks y PORT: https://docs.railway.com/deployments/healthchecks
- Conexión SSH CLI: https://docs.railway.com/cli/connect
- Respaldos: https://docs.railway.com/volumes/backups

> Esta guía describe qué configurar. **No afirma que se hayan creado recursos Railway ni que las pruebas ya hayan pasado.** Antes de publicar, comprobar la documentación actual de la plataforma.
