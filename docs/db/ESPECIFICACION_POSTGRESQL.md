# Especificación PostgreSQL de implementación — ÉticaDev v2

**Finalidad:** permitir a la IA implementar sin volver a preguntar sobre arquitectura, nombres de tablas, sesiones, puntuaciones o responsabilidades.

## 1. Alcance y autoridad

- Implementar PostgreSQL de **desarrollo**, con Flyway en Spring Boot y pruebas reales, sin datos personales reales.
- Modelo de origen: v5. Modelo de destino: `modelo-bd-v6.dbml` **22 tablas**.
- Sólo Integrante 1 modifica migraciones y documentación de esquema; Integrante 3 codifica los servicios Java y repositorios JPA; Integrante 2 codifica `ai/` (Groq).
- Elegir PostgreSQL 16 para desarrollo local y Testcontainers; migraciones compatibles con la versión concreta de PostgreSQL contratada en Railway, antes de producción.
- Cada cambio del SQL es una migración nueva: nunca alterar migraciones ya aplicadas en un entorno compartido.

## 2. Decisiones técnicas operativas (adoptadas como base para implementar)

Estas **no estaban todas aprobadas previamente**: aquí se fijan como convenciones de implementación para que la IA avance, sin atribuirlas retroactivamente a los acuerdos anteriores.

| Tema | Regla fija para desarrollo |
|---|---|
| Acceso | JWT de 15 min, sólo backend firma; autorización por usuario autenticado. |
| Refresh | Opaco aleatorio seguro de al menos 256 bits; hash en `sesiones_autenticacion`. Caducidad máxima absoluta por familia de 7 días; rotación en cada uso, detección de reutilización y revocación de familia. |
| Sesión de evaluación | Persistir en `sesiones_evaluacion` con `token_jti` UUID único, usuario, variante, contexto y expiración a los 30 minutos. Token firmado, nunca guardado íntegro. |
| Enviar evaluación | Una transacción: validar `jti`, estado y vigencia; comparar respuestas con claves privadas; insertar intento; marcar sesión consumida; aplicar energía, progreso e XP/insignias. Dos envíos jamás producen doble efecto. |
| Abandono/expiración evaluación | No cobrar energía ni otorgar XP. El descuento se produce al **enviar un intento fallido válido**. |
| Sesión de repaso | `sesiones_repaso.estado_juego` JSONB guarda progreso privado de la partida; `fecha_expiracion` a 30 minutos; acciones con bloqueo de fila e idempotencia. No se gastan energías. |
| Primera victoria repaso | 20 XP una única vez por combinación `(usuario_id, tipo_juego, ámbito)`, donde ámbito=GENERAL o uno de 4 niveles. 3 juegos × 5 ámbitos=15 recompensas=300 XP; XP previsto: 16×100 + 4×200 + 300 = **2700**. Repeticiones no vuelven a pagar. |
| Doble recompensa | `eventos_xp.clave_origen` estable (`lesson:<id>`, `level:<id>`, `review:<juego>:GENERAL` o `review:<juego>:LEVEL:<nivelId>`), `UNIQUE(usuario_id, clave_origen)`. |
| Idempotencia | Respuesta estable para misma clave + operación + petición. Si misma clave tiene carga diferente, 409. Usar `registros_idempotencia` para acciones de juegos y operaciones sin otra clave única; jamás almacenar contraseñas, tokens o PII. |
| Tiempo y energía | TIMESTAMPTZ UTC en datos, visualización según zona cliente; máximo 4 energías; recargar 1 por cada 21600 s completos bajo demanda; sólo un envío fallido de evaluación resta 1; operaciones atómicas. |
| FKs históricas | FKs compuestas aseguran que cada versión pertenezca a su lección. No mutar versiones antiguas usadas en variantes e intentos. |
| Groq | Sólo contenido educativo aprobado; nunca PII. Variantes y claves correctas almacenadas en servidor; sólo se entregan preguntas públicas. |
| Eliminación | Revocar sesiones, borrar datos personales y progreso cuando proceda, conservar catálogos y la constancia ARCO mínima, desvinculada del usuario. Implementar método transaccional y tests; no asumir borrado inmediato si existe obligación de bloqueo. |

## 3. Migrations Flyway concretas

- `V1__cuentas_documentos_sesiones.sql`: usuarios, versiones_documentos_legales, aceptaciones_legales, registros_privacidad, sesiones_autenticacion.
- `V2__contenido_versionado.sql`: niveles, lecciones, versiones_leccion, incluyendo FK compuesta con paso de publicación sin circularidad inválida.
- `V3__actividades_evaluaciones.sql`: variantes_actividad, variantes_fuentes, sesiones_evaluacion, intentos_evaluacion.
- `V4__progreso_gamificacion_repasos.sql`: progreso_leccion, progreso_nivel, estado_energia, sesiones_repaso, eventos_xp, insignias, insignias_usuario.
- `V5__derechos_arco_idempotencia.sql`: solicitudes_arco, eventos_solicitud_arco, registros_idempotencia.
- `V6__restricciones_indices.sql`: índices parciales, checks, integridad entre tablas no expresada en DBML; triggers necesarios documentados.
- `V7__catalogos_base.sql`: niveles 1–4 y catálogo de 10 insignias **con identificadores deterministas**. Lecciones sólo con textos efectivamente aprobados, sin fabricar material educativo.

**Nota de orden:** las FKs entre tablas creadas en distintas migraciones pueden añadirse con `ALTER TABLE` en V6; si un script requiere una tabla posterior, crear primero columnas/PK y después la FK. Se admite dividir V4 en dos migraciones si facilita el orden de dependencias; preservar numeración estable.

## 4. Integridad y seguridad

- Correo normalizado único; edad declarada `>= 18`; hash de contraseña sólo desde servicio Spring Security.
- FKs de datos dependientes `ON DELETE CASCADE` sólo tras auditar referencias; `solicitudes_arco.usuario_id ON DELETE SET NULL`; nunca borrar documentos legales ni contenidos globales por cascada de usuario.
- FK compuesta de `lecciones(version_vigente_id, id)` a `versiones_leccion(id, leccion_id)` construida vía `ALTER TABLE` después de ambas tablas, con índices únicos; **verificar orientación de las columnas**.
- FKs a `variantes_actividad` deben rechazar intentos con variante de otro ámbito; validar en servicio o constraint/trigger cuando no baste una FK.
- Sólo una versión legal activa por tipo mediante índice único parcial `(tipo_documento) WHERE activo`.
- El contenido JSONB debe cumplir esquema validado por Spring Boot y pruebas; `CHECK` no sustituye la validación semántica.
- Respuestas secretas y tokens nunca en vistas públicas, logs o seeds.

## 5. Datos compartidos e integración

- El Integrante 3 ejecuta Flyway y construye entidades/servicios; la IA del Integrante 1 sólo crea/actualiza SQL, DBML, pruebas de BD y README.
- El backend usa una base PostgreSQL única; Android y Web nunca se conectan directamente a PostgreSQL.
- El Integrante 2 genera contenidos de actividades; persistencia de variantes por Integrante 3 sobre el esquema definido por Integrante 1.
- No publicar semillas de usuarios reales ni contenido educativo atribuido falsamente al equipo.

## 6. Criterios de aceptación de PostgreSQL

1. Una instancia limpia de PostgreSQL 16 puede aplicar V1..V7 sin errores y reiniciar sin repetir migraciones.
2. Exactamente 22 tablas de negocio declaradas en DBML v6, más tablas de Flyway si corresponden; índices, checks y FKs presentes.
3. UNIQUE correo y progreso; valores de energía fuera de 0–4 rechazados; datos históricos de versiones preservados.
4. Repetir el mismo `jti` o `idempotencyKey` no genera un segundo intento, descuento o XP.
5. Misma clave y diferente carga produce error 409 desde el backend (prueba integrada con el Integrante 3).
6. Los eventos de XP únicos representan máximo 2700 XP según reglas definidas y se validan bajo transacciones concurrentes.
7. Eliminar datos de cuenta cuando corresponde no elimina catálogos, evita referencias huérfanas y conserva sólo el registro mínimo ARCO conforme a la política aplicable.
8. Las pruebas usan Testcontainers con PostgreSQL real; sin suposiciones de que H2 replica restricciones de PostgreSQL.

## 7. Manejo de conflicto

Si encuentras una inconsistencia real entre DBML v6 y OpenAPI, **no cambies la semántica pública en silencio**. Implementa la parte no ambigua, reporta la discrepancia concreta en el PR y propone el ajuste mínimo. No uses una pregunta genérica de planificación como sustituto de leer esta especificación.
