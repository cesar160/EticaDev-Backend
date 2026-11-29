# Uso del catálogo definitivo de ÉticaDev

## Estado

El catálogo contiene **contenido redactado completo**, no datos simulados ni fragmentos pendientes de redacción. Los 16 temas y 48 pantallas están listos para revisión académica. La aprobación docente y la confirmación de vigencia normativa **no están simuladas**.

## Integrante 1 — PostgreSQL

1. Validar JSON UTF-8, unicidad de `codigo` y sus 4 niveles × 4 lecciones.
2. Insertar niveles y lecciones mediante migración o seeder idempotente usando UUID estables; no confiar en el texto de título como clave.
3. Para `versiones_leccion` versión 1, serializar `pantallas[0]` con objetivo y fuentes en `concepto` JSONB, `pantallas[1]` con `caso_para_actividad` en `ejemplo` JSONB y `pantallas[2]` con glosario y competencias en `puntos_clave` JSONB. No hay que cambiar el esquema v6 para guardar el contenido.
4. Conservar versión histórica inmutable; cambiar `lecciones.version_vigente_id` al publicar una versión.
5. Inicializar las 10 insignias con reglas únicas verificadas con el backend.
6. Probar idempotencia de semillas, referencialidad, JSONB y versión vigente.

## Integrante 2 — Groq y Web

1. Tomar únicamente versiones publicadas de `versiones_leccion`; no solicitar a la IA inventar contenidos diferentes.
2. Generar quizzes con 5 preguntas de opción múltiple y una respuesta correcta; desafíos con 8 preguntas a partir de sus cuatro lecciones.
3. Aplicar validación de esquema, calidad educativa, duplicados, cobertura temática y clave correcta antes de publicar una variante.
4. Generar sopa y ahorcado con `banco_terminos_juegos` filtrado por lecciones completadas y normalizado sin tildes; no inventar palabras.
5. Nunca enviar datos personales, progreso ni email a Groq. Nunca enviar las respuestas correctas a Android ni Web antes de evaluar.

## Integrante 3 — Spring Boot

1. Servir la versión vigente de cada lección según OpenAPI.
2. Desbloquear secuencialmente; evaluar del lado del servidor; registrar intentos y otorgar XP con transacción e idempotencia.
3. Mantener separados contenidos maestros, variantes de IA, sesiones, progreso y recompensas.
4. Mantener máximo de cuatro energías y una recarga cada seis horas.
5. Actualizaciones de contenido no eliminan progreso ni cambian variantes asociadas a intentos anteriores.

## Criterios de publicación

- El equipo y el docente revisan hechos, claridad y tono de las 48 pantallas.
- Validar la versión de la ley mexicana de protección de datos antes del lanzamiento.
- Verificar licencias para toda ilustración que se añada en las pantallas.
- Confirmar que los contenidos se representan correctamente en los diseños de Figma para Android y Web.
