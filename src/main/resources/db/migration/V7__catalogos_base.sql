-- ÉticaDev — V7: catálogos base con identificadores deterministas.
-- Sólo estructura de niveles y las 10 insignias ya acordadas en el proyecto.
-- NO se siembran lecciones ni textos legales: son insumos externos no aprobados.
-- Los títulos de nivel son etiquetas estructurales, no contenido educativo publicado.

INSERT INTO niveles (id, orden, titulo, descripcion, fecha_publicacion, activo)
VALUES
    ('00000000-0000-4000-8000-000000000001', 1, 'Nivel 1', NULL, now(), true),
    ('00000000-0000-4000-8000-000000000002', 2, 'Nivel 2', NULL, now(), true),
    ('00000000-0000-4000-8000-000000000003', 3, 'Nivel 3', NULL, now(), true),
    ('00000000-0000-4000-8000-000000000004', 4, 'Nivel 4', NULL, now(), true)
ON CONFLICT (id) DO NOTHING;

-- Nombres y reglas tomados del catálogo acordado (EticaDev_Contexto_Completo_App_y_Base_de_Datos.json).
-- icono = NULL hasta que el asset definitivo sea suministrado.
INSERT INTO insignias (id, nombre, descripcion, icono, regla_desbloqueo, orden_visual, activa)
VALUES
    ('BDG_01', 'Primer paso',
     '¡Todo gran aprendizaje comienza con una lección!', NULL,
     'completar_1_leccion_distinta', 1, true),
    ('BDG_02', 'Raíces éticas',
     'Has construido tus primeras bases de aprendizaje.', NULL,
     'aprobar_desafio_nivel_1', 2, true),
    ('BDG_03', 'Buen criterio',
     'Tus conocimientos siguen creciendo.', NULL,
     'aprobar_desafio_nivel_2', 3, true),
    ('BDG_04', 'Mente responsable',
     'Cada decisión cuenta en el mundo digital.', NULL,
     'aprobar_desafio_nivel_3', 4, true),
    ('BDG_05', 'Ética en acción',
     'Estás preparado para aplicar tus conocimientos.', NULL,
     'aprobar_desafio_nivel_4', 5, true),
    ('BDG_06', 'Respuesta impecable',
     '¡Una actividad perfecta!', NULL,
     '5_aciertos_de_5_en_primer_intento_enviado_de_actividad_final_de_una_leccion', 6, true),
    ('BDG_07', 'Aprendiz dedicado',
     'Cinco lecciones, muchos conocimientos.', NULL,
     'completar_5_lecciones_distintas', 7, true),
    ('BDG_08', 'Gran avance',
     '¡Ya has superado más de la mitad del camino!', NULL,
     'completar_10_lecciones_distintas', 8, true),
    ('BDG_09', 'Mente versátil',
     'Has puesto a prueba tus habilidades de diferentes maneras.', NULL,
     'superar_al_menos_una_vez_cada_tipo_de_juego_de_repaso', 9, true),
    ('BDG_10', 'Maestría ÉticaDev',
     '¡Has completado todo el recorrido educativo!', NULL,
     'completar_16_lecciones_distintas', 10, true)
ON CONFLICT (id) DO NOTHING;
