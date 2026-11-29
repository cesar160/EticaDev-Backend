# Evidencias de ejecución — PostgreSQL v6 (Integrante 1)

Ejecución real, no simulada. Fecha: 2026-11-28. Repositorio: `EticaDev-Backend`, rama `feature/database`.

## Entorno

| Componente | Versión observada |
|---|---|
| Java (Temurin, portátil) | OpenJDK 21.0.13.1+2 LTS |
| Apache Maven | 3.9.9 |
| Docker Desktop / Engine | 29.9.2, API 1.56, Linux |
| Testcontainers | 2.0.5 (docker-java 3.7.1; requerido por Docker 29) |
| Imagen PostgreSQL | `postgres:16` → PostgreSQL 16.16 |
| Flyway | 10.10.0 |

`postgres:16` y las migraciones se ejecutaron dentro de contenedores efímeros creados por Testcontainers; cada clase de prueba levantó su propia instancia limpia. Las credenciales son las que genera Testcontainers, no credenciales reales.

## Comando

```powershell
$env:JAVA_HOME='...\jdk-21.0.13.1+2'
$env:PATH="$env:JAVA_HOME\bin;...\apache-maven-3.9.9\bin;$env:PATH"
mvn -B test
```

## Resultado

```
Tests run: 21, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Detalle por clase:

| Clase | Pruebas | Resultado |
|---|---|---|
| `CuentasSeguridadTest` | 6 | 6 OK |
| `EnergiaRepasoTest` | 4 | 4 OK |
| `EvaluacionIdempotenciaTest` | 6 | 6 OK |
| `MigracionesV6Test` | 4 | 4 OK |
| `SupresionCuentaTest` | 1 | 1 OK |

## Hechos verificados en la ejecución

- Flyway aplicó `V1..V7` en base vacía (`Successfully applied 7 migrations ... now at version v7`) y una segunda ejecución reportó `Schema "public" is up to date. No migration necessary.`
- 22 tablas de negocio presentes; FKs compuestas, checks, índices parciales, triggers y las dos funciones de V6 verificadas por catálogo (`information_schema`/`pg_catalog`).
- Estado tras V7 (antes de la etapa 2): 4 niveles y 10 insignias; 0 lecciones y 0 documentos legales (sin contenido inventado).
- Correo único, mayoría de edad, ausencia de columnas de secreto en claro, tipos de documento legales, consentimientos y vigencia de sesiones verificados.
- `jti` único, doble entrega de sesión bloqueada, idempotencia con clave duplicada/carga distinta, FKs de ámbito y de usuario cruzado verificados.
- 35 eventos XP (16 lecciones + 4 niveles + 15 repasos) suman exactamente 2700; duplicados y orígenes inválidos rechazados.
- Energía 0..4, recarga diferida y 8 descuentos concurrentes con version optimista: exactamente un ganador, saldo 0, sin negativos.
- Repaso con variante ajena rechazado; expiración conserva `estado_juego` y no gasta energía.
- Supresión de cuenta: datos personales eliminados, catálogos conservados, constancia ARCO desvinculada (`usuario_id IS NULL`, `fecha_supresion_bd` presente).

## Alcance de esta evidencia

Cubre esquema y SQL sobre PostgreSQL real. **No** cubre los servicios Java del Integrante 3: la resolución HTTP 409 para «misma clave, distinta carga» y la validación semántica de JSONB corresponden a esa capa y deben probarse en el test integrado compartido.

---

## Etapa 2 — integración del contenido educativo oficial v1 (2026-11-28)

Migración `V8__contenido_educativo_oficial.sql` aplicada sobre la misma rama, sin recrear la base ni tocar V1–V7. Flyway validó y aplicó 8 migraciones; la segunda ejecución reportó `Schema "public" is up to date. No migration necessary.`

```powershell
mvn -B test
Tests run: 27, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Clase | Pruebas | Resultado |
|---|---|---|
| `ContenidoEducativoTest` | 6 | 6 OK |
| `CuentasSeguridadTest` | 6 | 6 OK |
| `EnergiaRepasoTest` | 4 | 4 OK |
| `EvaluacionIdempotenciaTest` | 6 | 6 OK |
| `MigracionesV6Test` | 4 | 4 OK |
| `SupresionCuentaTest` | 1 | 1 OK |

Conteos verificados en PostgreSQL: **4 niveles, 16 lecciones, 16 versiones, 48 pantallas, 4 desafíos, 32 reactivos, 10 insignias, 109 términos y 16 relaciones desafío–versión fuente**. Comprobado además:

- Cada lección apunta a su versión 1 con FK compuesta válida; ninguna queda sin versión vigente; las tres pantallas están en `concepto`, `ejemplo` y `puntos_clave`.
- Fuentes, referencias, objetivos, casos, glosario, competencias y banco de términos se consultan por JSONB; `banco_terminos` suma exactamente 109 entradas únicas por `(leccion_codigo, termino)`.
- Los 4 desafíos guardan 8 reactivos cada uno, `claves_respuesta = '{}'` y 4 fuentes por desafío; las opciones siguen marcadas como `generadas_por_groq_y_validadas_por_backend`.
- `cargar_catalogo_educativo_oficial()` ejecutada dos veces extra: conteos y `md5(concepto::text)` de las 16 versiones permanecen idénticos (idempotencia e inmutabilidad).
- Consulta representativa de Spring Boot con `JOIN niveles → lecciones → versiones_leccion` devuelve las 16 filas con contenido vigente.

Durante esta etapa no se generaron preguntas de quiz ni cuadrículas de sopas de letras, no se añadieron tablas ni columnas al esquema v6 y no se modificaron las migraciones ya aplicadas.
