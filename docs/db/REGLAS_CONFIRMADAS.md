# Reglas funcionales confirmadas previamente

## Cerradas
| ID | Decisión | Implicación técnica |
|---|---|---|
| D01 | Android y Web completos | Dos frontends, misma API y PostgreSQL. |
| D02 | 4 niveles, 16 lecciones | Catálogo estable ordenado, desbloqueo secuencial. |
| D03 | Evaluación por lección 5 preguntas, aprobar >=4 | Califica servidor; intento histórico inmutable. |
| D04 | Desafío por nivel 8 preguntas, aprobar >=6 | Solo disponible tras 4 lecciones aprobadas. |
| D05 | 4 energías, +1 cada 6 h | Se calcula en servidor, bajo demanda; no cron obligatorio. |
| D06 | Error de evaluación -1 energía, aprobar -0 | La operación debe ser atómica e idempotente. |
| D07 | Repasos sin energía | Quiz, sopa de letras y ahorcado. |
| D08 | Primera aprobación lección +100 XP; nivel +200 XP | Sin pagos duplicados; Figma refleja esta regla. |
| D09 | 10 insignias; últimas 3 en Home | Ordenadas por obtención; catálogo separado. |
| D10 | Solo usuario final; >=18 años | Sin endpoint administrativo público. |
| D11 | Perfil: solo editar nombre y cambiar contraseña actual | Correo/edad no editables desde UI v1; canal legal de rectificación aparte. |
| D12 | Groq genera borradores desde contenido educativo | Backend valida; no enviar PII; variantes persistidas/reusadas. |
| D13 | Versionado inmutable de lecciones | No borrar XP/progreso al cambiar contenido. |
| D14 | Aviso de privacidad y términos versionados | Registrar presentación/lectura y aceptación de términos separadamente. |
| D15 | Sin recuperación de contraseña, rachas, ads, iOS ni tablet | No expandir alcance de forma unilateral. |


Notas: los campos, tablas, TTL y reglas de unicidad del repaso son decisiones técnicas de implementación posteriores; consultar especificación.
