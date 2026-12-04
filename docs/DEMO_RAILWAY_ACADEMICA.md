# Demo académica remota (perfil `academic-demo`)

Este perfil permite únicamente demostraciones temporales con datos sintéticos. No publica
textos jurídicos definitivos ni autoriza usuarios reales. El servicio tendrá una URL pública,
aunque se comparta solo con el profesor. El perfil `prod` conserva su bloqueo legal.

## Arranque y siembra automática

El servicio arranca con el perfil `academic-demo` (ver `Procfile`). Al iniciar, el componente
`DemoLegalSeeder` (`@Profile("academic-demo")`) ejecuta la semilla versionada
`scripts/seed-legal-demo.sql` —incluida en el jar como `legal/seed-legal-demo.sql`— y hace un
upsert idempotente de los dos documentos DEMO (ids `...0080`/`...0090`, versión `1.0.0-demo`).
No hace falta `psql` ni SQL manual: al desplegar, ambos documentos quedan disponibles con
`estado=DEMO`, `version=1.0.0-demo` y `avisoAcademico`. Reiniciar o redeployar no duplica filas.

## Antes de pedir autorización para crear recursos

1. Verificar en Railway el costo/plan de **un PostgreSQL y un backend adicionales**; no se
   consultaron ni se generaron cargos durante esta preparación.
2. Mostrar al propietario el costo previsto, el commit de la rama, las variables requeridas,
   la forma de apagar ambos recursos y confirmar autorización explícita.
3. Crear un **Environment vacío** `demo` (NO duplicar `production`); agregar PostgreSQL
   nuevo y servicio backend en la rama aprobada. Verificar host, base y usuario de BD
   contra los de production sin revelar ni copiar sus valores. No se puede demostrar
   aislamiento únicamente comprobando `SPRING_PROFILES_ACTIVE`.
4. Configurar solo en el backend del entorno `demo`:

   - `SPRING_PROFILES_ACTIVE=academic-demo`
   - `ETICADEV_DB_URL`, `ETICADEV_DB_USER`, `ETICADEV_DB_PASSWORD`: referencias al PostgreSQL
     del **mismo entorno**; red privada de Railway, sin URL pública de PostgreSQL.
   - `ETICADEV_JWT_SECRET`: distinto al de production.
   - `ETICADEV_DEMO_ACCESS_CODE`: valor aleatorio de 24+ caracteres, compartido en privado
     con el evaluador y escrito por este al crear una cuenta. Nunca en Expo, Git o capturas.
   - `ETICADEV_ALLOW_DEMO=true`, `ETICADEV_ALLOW_DRAFTS=false`,
     `ETICADEV_LEGAL_REVISION_APROBADA=false`.
   - `GROQ_API_KEY` opcional, solo servidor; sin ella se usa el generador local DEMO.

   No vincular secretos o variables heredadas del entorno production. Verificar región
   real de API y costes; la región de PostgreSQL no demuestra la de la API.

## Encendido y comprobación (solo tras autorización)

Verificar Flyway V1–V9 en el PostgreSQL **demo** vacío. La semilla `scripts/seed-legal-demo.sql`
se aplica **sola** al arrancar el perfil `academic-demo` (`DemoLegalSeeder`); no ejecutar SQL manual
ni `generar_seed_legal_publicado.py`. Comprobar que ambos documentos responden con `estado=DEMO`,
`version=1.0.0-demo` y `avisoAcademico`. Confirmar `GET /actuator/health`, acceso limitado al
registro, login y actividades de quiz/sopa/ahorcado con datos sintéticos. La solicitud de
eliminación devuelve `202 RECEIVED` y folio: no borra inmediatamente la cuenta.

En el frontend local configurar `.env` ignorado por Git con
`EXPO_PUBLIC_API_URL=https://<dominio-demo-real>/api/v1`; la URL es pública, pero el
código de acceso no se incluye en el bundle. Probar el flujo en Expo Go en dispositivo
real. No afirmar que está probado sin esa evidencia.

## Fallo o cierre

Si la BD o perfiles apuntan a production, detener el despliegue **antes de migrar**.
Si fallan migraciones, privacidad o rutas, detener demo y corregir en la rama; no
usar un respaldo de production. Al terminar la evaluación, deshabilitar el acceso,
apagar servicios, depurar las cuentas sintéticas y confirmar que no queden recursos
facturables. La eliminación de recursos requiere autorización del propietario.

Riesgos no resueltos para uso público real: access JWT residual de ~15 minutos,
ausencia de estrategia de backups automáticos/restauración de datos reales, verificación
de logs/metadatos, aprobación jurídica y supresión efectiva tras solicitud ARCO.
