# Pruebas que la IA debe crear y ejecutar

- Una base de datos limpia ejecuta todas las migraciones con Flyway.
- Duplicar correo normalizado falla; edad <18 falla; contraseña sólo existe como `password_hash`.
- Dos usuarios no pueden asociar intentos/XP cruzados a su cuenta.
- `lecciones.version_vigente_id` no puede señalar versión de otra lección.
- La versión aprobada y la variante de una evaluación corresponden a una lección/nivel real.
- `sesiones_evaluacion.token_jti` único; la misma sesión no produce doble evaluación aunque reenvíen distinta clave.
- El mismo evento de XP no se duplica; máximo teórico 2700 basado en orígenes oficiales.
- `estado_energia.energia_actual` 0..4; concurrencia no produce saldo negativo.
- Una sesión de repaso expira, conserva el estado hasta que corresponda depurar y no gasta energía.
- Una cuenta borrada elimina progreso, intentos, energía, sesiones, XP e insignias; catálogo global permanece; solicitud ARCO queda sin vínculo personal.
- No se guarda en claro refresh token, clave Groq ni contraseña.

Separar: tests unitarios del SQL/DDL, Testcontainers, tests integrados con el backend Java (propiedad compartida con Integrante 3). Usar fixtures ficticios.
