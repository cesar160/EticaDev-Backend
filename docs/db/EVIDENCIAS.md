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
- Catálogo sembrado: 4 niveles y 10 insignias; 0 lecciones y 0 documentos legales (sin contenido inventado).
- Correo único, mayoría de edad, ausencia de columnas de secreto en claro, tipos de documento legales, consentimientos y vigencia de sesiones verificados.
- `jti` único, doble entrega de sesión bloqueada, idempotencia con clave duplicada/carga distinta, FKs de ámbito y de usuario cruzado verificados.
- 35 eventos XP (16 lecciones + 4 niveles + 15 repasos) suman exactamente 2700; duplicados y orígenes inválidos rechazados.
- Energía 0..4, recarga diferida y 8 descuentos concurrentes con version optimista: exactamente un ganador, saldo 0, sin negativos.
- Repaso con variante ajena rechazado; expiración conserva `estado_juego` y no gasta energía.
- Supresión de cuenta: datos personales eliminados, catálogos conservados, constancia ARCO desvinculada (`usuario_id IS NULL`, `fecha_supresion_bd` presente).

## Alcance de esta evidencia

Cubre esquema y SQL sobre PostgreSQL real. **No** cubre los servicios Java del Integrante 3: la resolución HTTP 409 para «misma clave, distinta carga» y la validación semántica de JSONB corresponden a esa capa y deben probarse en el test integrado compartido.
