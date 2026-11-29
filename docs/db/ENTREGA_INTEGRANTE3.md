# Entrega técnica al Integrante 3 (Spring Boot)

Rama: `feature/database`. Migraciones: `src/main/resources/db/migration/V1..V8__*.sql`. Configuración: `src/main/resources/application-db.yml` (perfil `db`, sin secretos; variables `ETICADEV_DB_URL`, `ETICADEV_DB_USER`, `ETICADEV_DB_PASSWORD`).

## Cómo integrar

1. Ejecutar Flyway desde la aplicación sobre PostgreSQL 16: `locations: classpath:db/migration`, `validate-on-migrate: true`, `baseline-on-migrate: false`, `clean-disabled: true`.
2. Construir entidades JPA sobre las 22 tablas del DBML v6 (`docs/db/modelo-bd-v6.dbml`). No crear tablas desde JPA (`ddl-auto: validate` recomendado).
3. Activar el perfil `db` y suministrar credenciales por entorno. No commitear credenciales ni claves de Groq.

## Funciones y reglas ya implementadas en SQL

| Objeto | Uso desde el servicio |
|---|---|
| `recargar_energia(:usuarioId)` | Llamar bajo demanda antes de leer/descontar energía. Bloquea la fila, +1 por cada 21600 s, tope 4. |
| `suprimir_cuenta_usuario(:usuarioId)` | Supresión transaccional: borra datos personales y progreso; conserva catálogos y deja `solicitudes_arco.usuario_id = NULL` con `fecha_supresion_bd`. |

El servicio debe usar `version_optimista` en el `UPDATE` de energía (`WHERE energia_actual > 0 AND version_optimista = :esperada`) para que la concurrencia no produzca saldo negativo.

## Restricciones que el backend puede usar como fuente de verdad

- `usuarios.correo_normalizado` único; `edad_declarada >= 18`; sólo `password_hash` (Argon2id).
- `sesiones_evaluacion.token_jti` único y `intentos_evaluacion.sesion_evaluacion_id` único: un segundo envío de la misma sesión falla aunque cambie la clave de idempotencia.
- `registros_idempotencia(usuario_id, operacion, clave)` único con `huella_solicitud` SHA-256. Si la clave se repite con otra huella, PostgreSQL devuelve `23505`; **el backend debe traducir ese caso a HTTP 409** (misma clave/carga distinta) y devolver la respuesta guardada en `resultado_publico` cuando la huella coincida. No guardar secretos en `resultado_publico`.
- FKs compuestas impiden: versión vigente/aprobada de otra lección, variante de otro ámbito y XP que referencie intentos o repasos de otro usuario.
- `eventos_xp(usuario_id, clave_origen)` único, con claves `lesson:<uuid>`, `level:<uuid>`, `review:<juego>:GENERAL`, `review:<juego>:LEVEL:<uuid>`; cantidades 100/200/20. Tope teórico 2700 XP.
- Triggers validan tipo de documento legal (términos vs. privacidad), coherencia de consentimientos, origen de variantes y juego de la sesión de repaso.
- `estado_energia.energia_actual` entre 0 y 4; recarga diferida sin cron.

## Datos cargados y pendientes

- Sembrado: 4 niveles (`00000000-0000-4000-8000-00000000000{1..4}`) y 10 insignias (`BDG_01`..`BDG_10`, nombres y reglas del catálogo acordado, `icono = NULL`).
- Sembrado en V8: 16 lecciones con 48 pantallas, 4 desafíos fuente y 109 términos del catálogo oficial v1; 10 insignias con nombres, reglas y orden oficiales. Detalle y consultas: [`CONTENIDO_EDUCATIVO.md`](CONTENIDO_EDUCATIVO.md).
- No sembrado: documentos legales, responsable/canal ARCO, plazos de retención ni credenciales. El contenido está pendiente de aprobación académica: sírvelo como versión vigente, pero no lo presentes como aprobado. Las respuestas de quiz/sopa/ahorcado las genera Groq y las valida el backend; no exponer `claves_respuesta`.

## Pruebas

```powershell
mvn -B test
```

27 pruebas, todas ejecutadas contra PostgreSQL 16.16 con Testcontainers 2.0.5 (6 nuevas de contenido educativo); evidencia en `docs/db/EVIDENCIAS.md`. La validación HTTP 409 y la validación semántica de JSONB siguen siendo responsabilidad del test integrado con el servicio Java.

## Discrepancias reportadas

Ver `docs/db/README.md`, sección «Discrepancias detectadas con openapi.yaml»: OpenAPI menciona DBML v5 y `reviewUniquenessScope` como no cerrado; se implementó v6 y la regla fija de la especificación sin alterar el contrato HTTP.
