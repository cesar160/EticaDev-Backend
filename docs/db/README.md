# ÉticaDev — PostgreSQL v6 (Integrante 1)

Implementación física del modelo DBML v6 (22 tablas) mediante Flyway, con pruebas sobre **PostgreSQL real** (Testcontainers, imagen `postgres:16`). Esquema local de desarrollo; sin datos personales reales, textos educativos inventados ni credenciales.

## Fuentes de verdad (en esta carpeta)

| Archivo | Uso |
|---|---|
| `REGLAS_CONFIRMADAS.md` | Decisiones funcionales cerradas (D01–D15). No se reabren. |
| `ESPECIFICACION_POSTGRESQL.md` | Convenciones técnicas de implementación (TTL, energía, XP, idempotencia). |
| `modelo-bd-v6.dbml` | Estructura lógica vigente: 22 tablas. |
| `openapi.yaml` | Contrato HTTP (cuerpos, códigos, reglas públicas). |
| `INSUMOS_EXTERNOS_Y_PUBLICACION.md` | Datos que NO deben inventarse ni bloquean el esquema local. |
| `PRUEBAS_ACEPTACION.md` / `PROMPT_INICIO_IA.md` / `README_INICIO.md` / `AGENTS_POSTGRESQL.md` | Instrucciones del kit y criterios de prueba. |

## Auditoría corta de relaciones

Dependencias observadas en el DBML v6, agrupadas para un orden de migración sin circularidad:

1. `usuarios` ← aceptaciones, registros de privacidad, sesiones de autenticación, progreso, intentos, sesiones de evaluación/repaso, energía, XP, insignias de usuario, idempotencia y solicitudes ARCO (`ON DELETE SET NULL`).
2. `versiones_documentos_legales` ← aceptaciones y registros de privacidad (se conservan; nunca se borran por cascada de usuario).
3. `niveles` → `lecciones` → `versiones_leccion`. El puntero `lecciones.version_vigente_id` se resuelve con FK compuesta `(id, version_vigente_id) → (leccion_id, id)` en V6, tras crear ambos lados.
4. `variantes_actividad` ← `variantes_fuentes` (a `versiones_leccion`). Las FKs compuestas `(variante_id, leccion_id|nivel_id)` se añaden en V6; requieren `UNIQUE(id, leccion_id)` y `UNIQUE(id, nivel_id)`.
5. `sesiones_evaluacion` ← `intentos_evaluacion` (FK simple `UNIQUE` en `sesion_evaluacion_id` impide doble entrega).
6. `eventos_xp` → intentos y sesiones de repaso mediante FKs compuestas con `usuario_id`, para impedir referencias cruzadas entre cuentas.
7. `solicitudes_arco` → `eventos_solicitud_arco` (bitácora mínima; sobrevive a la supresión del usuario).

Las relaciones markdown/diagrama no crean tablas: los `TableGroup` del DBML son sólo agrupaciones visuales.

## Plan de migraciones (ejecución en orden)

| Migración | Contenido |
|---|---|
| `V1__cuentas_documentos_sesiones.sql` | usuarios, versiones legales, aceptaciones, registros de privacidad, sesiones de autenticación; índice parcial de versión legal activa. |
| `V2__contenido_versionado.sql` | niveles, lecciones, versiones_leccion; `UNIQUE(leccion_id, id)` para FK compuesta. |
| `V3__actividades_evaluaciones.sql` | variantes_actividad, variantes_fuentes, sesiones_evaluacion, intentos_evaluacion; unicidad de `jti`, de sesión por intento y de idempotencia. |
| `V4__progreso_gamificacion_repasos.sql` | progreso_leccion, progreso_nivel, estado_energia, sesiones_repaso, eventos_xp, insignias, insignias_usuario. |
| `V5__derechos_arco_idempotencia.sql` | solicitudes_arco (`usuario_id ON DELETE SET NULL`), eventos_solicitud_arco, registros_idempotencia. |
| `V6__restricciones_indices.sql` | FKs compuestas, índices parciales, triggers de coherencia, reglas de XP y funciones `recargar_energia` / `suprimir_cuenta_usuario`. |
| `V7__catalogos_base.sql` | 4 niveles y 10 insignias con IDs deterministas. **Sin lecciones ni textos legales**: insumos no aprobados. |
| `V8__contenido_educativo_oficial.sql` | Función idempotente `cargar_catalogo_educativo_oficial()`: 16 lecciones/versiones, 48 pantallas en JSONB, 4 desafíos fuente, 109 términos y actualización de niveles/insignias con el catálogo oficial. |

Cada cambio posterior debe ser una migración nueva; nunca editar una ya aplicada en un entorno compartido.

## Inventario de FKs compuestas y controles relevantes

- `lecciones(id, version_vigente_id)` y `progreso_leccion(leccion_id, version_aprobada_id)` → `versiones_leccion(leccion_id, id)`.
- `sesiones_evaluacion(variante_id, leccion_id|nivel_id)` y `intentos_evaluacion(variante_id, leccion_id|nivel_id)` → `variantes_actividad(id, leccion_id|nivel_id)`.
- `eventos_xp(usuario_id, referencia_intento_id)` → `intentos_evaluacion(usuario_id, id)`; `eventos_xp(usuario_id, referencia_sesion_id)` → `sesiones_repaso(usuario_id, id)`, ambas `ON DELETE CASCADE`.
- `solicitudes_arco.usuario_id` → `usuarios.id` `ON DELETE SET NULL`; catálogos y documentos legales sin cascada de usuario.

Índices únicos parciales y de negocio: `uq_documento_legal_activo_por_tipo`, `uq_usuarios_correo_normalizado`, `uq_sesion_evaluacion_jti`, `uq_intento_por_sesion`, `uq_evento_xp_usuario_origen`, `uq_idempotencia_operacion`, `uq_sesiones_usuario_id`, entre otros. Índices parciales: sesiones activas, evaluaciones preparadas, idempotencias en proceso y solicitudes ARCO pendientes.

Triggers/funciones de V6:
- Tipo de documento legal correcto y activo en aceptaciones (términos) y registros de privacidad (aviso).
- Revocación de consentimiento sólo tras otorgamiento previo.
- `variantes_fuentes` coherente con el ámbito de la variante; variante de repaso sólo en sesiones de repaso y del mismo juego; variante de sesión de evaluación de ese ámbito.
- Clave de XP con origen existente y cantidad según la regla (100/200/20).
- `recargar_energia(uuid)`: recarga diferida con bloqueo de fila, +1/21600 s, tope 4.
- `suprimir_cuenta_usuario(uuid)`: borrado transaccional, conserva catálogos y desvincula la constancia ARCO.

## Ejecutar

Requiere Java 21, Maven 3.9+ y Docker (para Testcontainers):

```powershell
mvn test
```

`PostgresBaseTest` levanta `postgres:16`, aplica V1..V7 desde `src/main/resources/db/migration` con la misma configuración Flyway que usará la aplicación, y ejecuta las pruebas de `src/test/java/com/eticadev/db`. Las credenciales del contenedor son efímeras, generadas por Testcontainers.

Testcontainers 2.x es necesario con Docker Engine 29 ( API 1.56): las versiones 1.x usan un docker-java demasiado antiguo y fallan al detectar el daemon. Cada método de prueba limpia las tablas de negocio y vuelve a sembrar los catálogos de V7, porque Testcontainers 2.x reutiliza el contenedor entre clases.

Resultados reales y detalle del entorno: [`EVIDENCIAS.md`](EVIDENCIAS.md). Resumen para el servicio Java: [`ENTREGA_INTEGRANTE3.md`](ENTREGA_INTEGRANTE3.md). Integración del contenido educativo oficial: [`CONTENIDO_EDUCATIVO.md`](CONTENIDO_EDUCATIVO.md); JSON fuente en `docs/db/contenido/`.

Para la aplicación Spring Boot del Integrante 3: activar el perfil `db` (`application-db.yml`) y suministrar `ETICADEV_DB_URL`, `ETICADEV_DB_USER` y `ETICADEV_DB_PASSWORD` desde el entorno; `clean-disabled: true`, `baseline-on-migrate: false`.

## Decisiones técnicas nuevas (no acuerdos históricos)

JWT de 15 min; refresh opaco de 256 bits con hash, familia de 7 días y rotación; sesión de evaluación y de repaso de 30 min; primer triunfo de repaso +20 XP por `(usuario, tipo_juego, ámbito)`; tope teórico `16×100 + 4×200 + 15×20 = 2700` XP. Están fijadas en la especificación para implementar; si el equipo las cambia, actualizar la especificación y las migraciones correspondientes.

## Insumos pendientes (no bloquean el esquema)

Ya integrados (V8): textos de las 16 lecciones y 48 pantallas, 4 desafíos y 109 términos del catálogo oficial v1, pendiente de aprobación académica. Sigue sin generarse: textos legales definitivos, identidad/canal del responsable, plazos legales de bloqueo y retención, credenciales de Groq/PostgreSQL/Railway ni assets de insignias (`icono` queda NULL). Las preguntas de quiz y las cuadrículas de sopa de letras corresponden a Groq/backend.

## Discrepancias detectadas con `openapi.yaml`

1. La descripción general del OpenAPI menciona «modelo lógico DBML v5»; el kit vigente y esta implementación usan **v6 (22 tablas)**. No se cambió la semántica pública: sólo se alinea el esquema con el DBML vigente.
2. `RewardRules.reviewUniquenessScope` dice «sujeta a cierre del equipo» mientras la especificación fija `GAME_TYPE_AND_SCOPE`; se implementó la regla fija de la especificación (15 orígenes de repaso).
3. `AssessmentSession` exige energía positiva **para preparar**; coincide con no descontar energía al preparar y sí descontar 1 sólo en un envío fallido válido.
