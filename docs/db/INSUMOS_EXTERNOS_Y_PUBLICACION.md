# Insumos externos y autorizaciones necesarias para producción

Estos puntos NO son decisiones de arquitectura pendientes ni deben bloquear la creación del esquema, migraciones o pruebas de PostgreSQL.

1. **Textos definitivos de las 16 lecciones y 10 insignias**: puede construirse el esquema y sembrarse el catálogo de niveles y los nombres/reglas de insignias ya acordados. **No se debe publicar contenido educativo inventado**. Los contenidos no suministrados se marcan `DRAFT` y no se exponen al cliente.
2. **Textos legales, identidad del responsable y canal ARCO reales**: se requieren antes de publicar la aplicación. El esquema ya permite versionarlos y registrar la recepción/trámite; no inventar datos del responsable ni medios de contacto.
3. **Periodo legal de bloqueo, conservación de constancias y retención efectiva de respaldos**: se confirman con revisión jurídica y configuración real de Railway. No elegir arbitrariamente 30/90 días ni declarar cumplimiento legal sólo por tener tablas. El esquema soporta `fecha_fin_bloqueo`/`fecha_depuracion_constancia` configurables.
4. **Credenciales y hosting reales**: claves de Groq, contraseña PostgreSQL, dominio, CORS y cuentas Railway/Vercel deben ser suministrados por responsables, nunca incluirse en código o test.
5. **Validación por el equipo de convenciones técnicas nuevas:** 15m JWT, 7d refresh, 30m sesión y regla de 20 XP por combinación juego-ámbito se fijaron aquí para arrancar la implementación; **son decisiones nuevas propuestas**, no deben anunciarse como acuerdos históricos. Si el equipo las cambia, actualizar una sola fuente de verdad y migraciones correspondientes.

La IA puede completar **toda la implementación local de PostgreSQL sin solicitar estos datos**. No puede certificar cumplimiento jurídico, publicar contenido no aprobado o conectar a producción sin los insumos correspondientes.
