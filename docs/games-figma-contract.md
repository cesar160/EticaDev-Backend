# Repaso: contrato de partidas para los frames Figma

La API conserva `/games/options`, `/games/sessions`,
`/games/sessions/{id}`, `/games/sessions/{id}/actions` y `/abandon`.
Todas las acciones llevan `Idempotency-Key` y cuerpo `{ "action": ... }`.
Los modos son `GENERAL` (sin levelId) y `LEVEL` (con levelId).

## Quiz

`activity.questions` contiene preguntas/opciones con IDs. El cliente presenta
una pregunta y envía `{type:"QUIZ_CHOICE",itemId,optionId}` al continuar.
Una respuesta registrada es definitiva. Una opción inexistente se rechaza.
Finaliza con cinco respuestas; requiere cuatro aciertos.

## Sopa de letras

`activity.cells` es una matriz de letras; `targetWords` contiene IDs y palabras.
La acción es `{type:"WORD_FOUND",wordId,start:{row,col},end:{row,col}}`
con índices desde cero. El servidor verifica límites, línea recta horizontal,
vertical o diagonal y texto objetivo (también en sentido inverso).
Enviar solo el ID no es válido. Repetir una palabra no suma progreso.
`progress.foundSelections` conserva los extremos confirmados para restaurar
el resaltado al volver a cargar la partida.

Encontrar las seis palabras completa la partida. El botón Continuar puede
enviar `{type:"FINISH_WORD_SEARCH"}` para terminar incompleta, sin recompensa.

## Ahorcado

`activity.puzzles` contiene ID, pista, longitud y `maxMistakes` (6).
La API de juegos elimina `terms`: no entrega las soluciones.
`progress.currentItemId`, `revealedMask`, `guessedLetters` y
`mistakesRemaining` describen la palabra actual. `_` representa una letra oculta.

`{type:"LETTER_GUESS",puzzleId,letter}` acepta una letra A–Z o Ñ.
Repetir una letra no descuenta intentos ni suma aciertos. IDs de otra palabra
y letras inválidas se rechazan. Descubrir la palabra suma un acierto; agotar
intentos no suma. Ambos estados habilitan Continuar.
`{type:"NEXT_WORD",puzzleId}` avanza solamente tras resolver/agotar la palabra.
Después de cinco palabras se evalúa el resultado.

Se conserva el mínimo oficial de `/app/rules`: **4 de 5** en ahorcado.
El frame de intento que dice “necesitas 3” está desactualizado respecto a esa regla.
`activity.minCorrect` comunica el mínimo al cliente (quiz 4, sopa 6, ahorcado 4).

## Resultados y variantes

La vista usa `result.success`, `correctCount`, `totalItems`, `xpAwarded` y
`energySpent`. Solo la primera victoria por juego/ámbito otorga 20 XP;
el repaso no consume energía. Sesiones expiradas/abandonadas no aceptan acciones.

Las nuevas variantes usan esquema 3. Las variantes con esquema
anterior no se reutilizan para nuevas partidas; no se eliminan registros.
Para probar la nueva mecánica se debe iniciar una partida nueva.
El generador local usa el constructor real de tableros; Groq sigue siendo
una fuente alternativa de términos y preguntas, no de reglas ni recompensas.

## Evaluaciones de lección con sopa o ahorcado

`lecciones.tipo_actividad_final` decide el tipo de actividad final. La migración
`V9` distribuye las lecciones activas en 8 `QUIZ`, 4 `SOPA` y 4 `AHORCADO`
(según su posición dentro del nivel), usando `itemCount` 5, 6 y 5
respectivamente, con mínimo 4 en los tres casos. `/evaluations/submit` acepta respuestas con el discriminador `type`:
`QUIZ` (`itemId`, `optionId`), `WORD_SEARCH` (`itemId`, `startRow`, `startCol`,
`endRow`, `endCol`) o `HANGMAN` (`itemId`, `guessedLetters`). El servidor
califica contra las claves privadas y respeta el orden de letras y el máximo
de errores del ahorcado; el cliente nunca envía puntajes.
El frontal reutiliza los mismos tableros del repaso para estas evaluaciones.
