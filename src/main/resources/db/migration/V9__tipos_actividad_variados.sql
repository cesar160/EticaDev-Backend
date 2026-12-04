-- Distribuye los tres tipos de actividad final entre las lecciones publicadas.
-- El orden por posición mantiene un primer quiz en cada nivel y alterna sopa y ahorcado.
UPDATE lecciones
SET tipo_actividad_final = CASE
    WHEN posicion % 3 = 1 THEN 'QUIZ'
    WHEN posicion % 3 = 2 THEN 'SOPA'
    ELSE 'AHORCADO'
END
WHERE activo;
