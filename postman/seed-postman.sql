-- Semilla SOLO para pruebas manuales con Postman en local.
-- Generada desde documentos_legales_plantilla.json (paquete legal v1.0).
-- Los textos son BORRADORES: contienen marcadores [[...]] y su version es 1.0.0-draft.
-- NO son documentos publicados. NO usar en produccion.
-- El backend solo los sirve con eticadev.legal.allow-drafts=true (perfil 'local').
-- activo=true es necesario por las guardas de la migracion V6; NO implica aprobacion.
-- Nota de integridad: activo y fecha_publicacion no pueden reflejar 'publicacion aprobada'
-- porque la bd de I1 no tiene columna de estado editorial. Propuesto a I1.

INSERT INTO versiones_documentos_legales
    (id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo)
VALUES
    ('00000000-0000-4000-8000-000000000080', 'terminos', '1.0.0-draft', '# Términos y Condiciones de Uso de ÉticaDev

**Versión de trabajo:** 1.0.0-draft · **Estado:** sujeto a identificación del operador y validación. **Fecha de texto:** 29/11/2026.

## 1. Servicio y operador

ÉticaDev es una aplicación educativa gratuita sobre ética, legislación y responsabilidad en tecnologías de la información, disponible en Android y en una versión web. El servicio es ofrecido por [[NOMBRE DEL OPERADOR O TITULAR DEL SERVICIO]], con contacto en [[CORREO DE SOPORTE REAL]] y domicilio en [[DOMICILIO DEL OPERADOR]]. Si es un prototipo académico y no un servicio abierto al público, este hecho debe comunicarse expresamente antes de habilitar registros reales.

## 2. Uso permitido y requisitos

El servicio está destinado a personas de **18 años o más**. La persona usuaria se compromete a proporcionar información de registro correcta, proteger sus credenciales y utilizar la aplicación de manera lícita y respetuosa. No debe intentar acceder a cuentas ajenas, alterar evaluaciones ni interferir deliberadamente con el servicio.

## 3. Funcionalidad educativa

ÉticaDev ofrece cuatro niveles con 16 lecciones, actividades de evaluación, desafíos y juegos de repaso. El contenido tiene **fines formativos**: no constituye asesoría jurídica, profesional o de seguridad personalizada. Las leyes y normas pueden cambiar; se procurará mantener los materiales revisados y versionados.

## 4. Gamificación

La aplicación utiliza energía, puntos de experiencia (XP) e insignias para mostrar avances. Estos elementos no tienen valor económico ni se canjean por bienes o dinero. Las reglas del producto estarán disponibles dentro de la aplicación; una modificación sustancial no debe borrar injustificadamente el progreso previamente registrado.

## 5. Cuenta y seguridad

Las funciones de progreso requieren una cuenta. Se permite modificar el nombre y cambiar la contraseña con la contraseña vigente, de acuerdo con las funciones de la versión inicial. No se ofrece recuperación automática de contraseña en esta versión. La persona usuaria puede solicitar la cancelación de la cuenta desde Perfil. Su tratamiento se explica en el Aviso de Privacidad.

## 6. Contenido, licencias y autoría

Los textos, la marca ÉticaDev, las ilustraciones de Tapi, los diseños y el software están sujetos a los derechos que correspondan a sus autores y a las licencias de terceros. El acceso al servicio no transfiere su propiedad intelectual. Se permite usar el material para aprendizaje personal, sin perjuicio de las autorizaciones que exijan las licencias aplicables. El proyecto deberá conservar su inventario de recursos y atribuciones reales.

## 7. Disponibilidad y cambios

El servicio puede experimentar interrupciones por mantenimiento o fallos de infraestructura. El operador procurará informar cambios relevantes y atender errores; no se excluyen los derechos de las personas usuarias previstos por la legislación aplicable. Las modificaciones importantes a estos términos se publicarán con identificador de versión y fecha, y cuando corresponda se requerirá una nueva aceptación.

## 8. Protección de datos y contacto

El tratamiento de datos se describe en el Aviso de Privacidad, disponible en [[URL O SECCIÓN DEL AVISO]]. Consultas generales: [[CORREO SOPORTE REAL]]. Derechos ARCO: [[CORREO ARCO REAL]]. El contenido legal debe ser consistente entre Android, Web y Spring Boot.

## 9. Legislación aplicable

El servicio se regirá por las disposiciones mexicanas que correspondan según la identidad y operación real del responsable, sin perjuicio de los derechos irrenunciables de las personas usuarias. No se fijan jurisdicción o renuncias de derechos sin revisión jurídica.
', 'dc15514ec53dc4b4db540a00570f8894b887cd1504a1066cce9704971103068d', '2026-11-29T00:00:00Z', true),
    ('00000000-0000-4000-8000-000000000090', 'privacidad', '1.0.0-draft', '# Aviso de Privacidad Integral de ÉticaDev

**Versión de trabajo:** 1.0.0-draft · **Estado:** pendiente de identificar responsable, canal ARCO y validación jurídica · **Última actualización:** 29/11/2026.

## 1. Identidad y domicilio del responsable

[[NOMBRE LEGAL O DENOMINACIÓN DEL RESPONSABLE]], con domicilio en [[DOMICILIO DEL RESPONSABLE: CALLE, NÚMERO, CIUDAD, ESTADO, CÓDIGO POSTAL, MÉXICO]], es quien determina las finalidades y medios del tratamiento de datos personales efectuado mediante ÉticaDev. La aplicación es un proyecto educativo sobre ética y legislación en tecnologías de la información.

**Contacto de privacidad y derechos ARCO:** [[CORREO ARCO REAL Y OPERATIVO]]. **Canal alternativo, si existe:** [[URL O MEDIO ALTERNATIVO; SI NO EXISTE, ELIMINAR]]. No debe declararse a la universidad ni a una persona del equipo como responsable sin su aceptación y sin comprobar quién controla efectivamente el tratamiento.

## 2. Datos tratados

Para crear y administrar la cuenta se tratan: nombre, correo electrónico, edad declarada y credenciales de autenticación. La contraseña se procesa para obtener un hash seguro; no se almacena deliberadamente en texto legible. Para prestar el servicio también se generan datos de uso: progreso por nivel y lección, versiones de contenido cursadas, respuestas y resultados de actividades, intentos, XP, energía, insignias, partidas de repaso, eventos de sesión y solicitudes relacionadas con privacidad. Para atender una solicitud ARCO podrían requerirse datos mínimos de verificación de identidad y de contacto para responderla, atendiendo a la minimización.

No se solicita que las personas introduzcan datos sensibles en las actividades. ÉticaDev no está diseñada para recopilar datos biométricos ni de ubicación precisa. Si la implementación real registra direcciones IP u otros datos técnicos mediante registros del servidor o proveedores, **deberá documentarse su alcance real y actualizarse este aviso antes de publicar**.

## 3. Finalidades del tratamiento

**Necesarias para el servicio:** registrar y autenticar cuentas; comprobar el requisito de edad declarada; mantener la sesión; presentar lecciones y actividades; conservar evaluaciones, progreso, recompensas y versiones históricas; prevenir accesos no autorizados; atender soporte relacionado con el servicio, solicitudes ARCO y cancelación de cuenta; mantener controles de seguridad y registros mínimos pertinentes.

**Finalidades adicionales:** no se prevé publicidad, venta de datos ni mercadotecnia personalizada en la primera versión. Si posteriormente se introducen finalidades secundarias, deberán informarse por separado y habilitar los mecanismos de consentimiento o negativa que correspondan antes de iniciarlas.

## 4. Encargados, proveedores y transferencias

La infraestructura prevista utiliza **Spring Boot y PostgreSQL en Railway** y **Next.js en Vercel** para la versión web. Estos proveedores pueden intervenir en la prestación del servicio de infraestructura; su identidad contractual, localización de alojamiento, condiciones y funciones efectivas deben comprobarse antes del lanzamiento. **Groq** se utiliza para elaborar actividades basadas en contenidos educativos revisados; por diseño, no se le enviarán datos personales, perfiles, correos, identificadores de cuenta, resultados individuales ni solicitudes ARCO. Se deberán aplicar controles técnicos que impidan incluir esa información en los prompts o logs.

No se proyecta la venta de datos personales ni transferencias para fines comerciales. Cualquier comunicación a terceros distintos de encargados deberá evaluarse e informarse de acuerdo con la ley aplicable y, cuando proceda, recabar el consentimiento correspondiente. **No declarar ausencia total de transferencias sin verificar los flujos reales de hosting, soporte, seguridad y registros.**

## 5. Seguridad

Se prevén conexiones cifradas, controles de acceso, autenticación, almacenamiento de contraseñas mediante hash, gestión de sesiones y medidas para limitar el acceso a datos. Las medidas descritas deben corresponder a controles efectivamente implementados y probados; ningún sistema puede prometer seguridad absoluta. Las credenciales de servicio y claves de Groq no deben exponerse en Android, Next.js ni repositorios públicos.

## 6. Conservación y eliminación

Los datos se conservan mientras sean necesarios para las finalidades informadas y durante los periodos adicionales que resulten legalmente exigibles, conforme a una política documentada del responsable. La solicitud de cancelar una cuenta inicia el procedimiento correspondiente y puede implicar bloqueo previo y supresión posterior, cuando legalmente proceda. **No se promete un plazo fijo universal para el borrado o los respaldos** hasta que se haya documentado y aprobado la política de retención, incluyendo copias de seguridad, logs y registros mínimos de cumplimiento.

## 7. Derechos ARCO y revocación

La persona titular puede ejercer los derechos de **acceso, rectificación, cancelación y oposición** enviando una solicitud a [[CORREO ARCO REAL Y OPERATIVO]] o usando [[CANAL ALTERNATIVO APROBADO, SI EXISTE]]. Debe indicar nombre y medio de respuesta; acreditar identidad o representación por un mecanismo proporcional; describir el derecho solicitado y, cuando corresponda, identificar los datos afectados y la corrección deseada.

El responsable comunicará su determinación dentro del **plazo legal máximo de 20 días** desde la recepción de una solicitud que cumpla los requisitos. Si procede, la hará efectiva dentro de los **15 días siguientes a la comunicación**. Los plazos pueden ampliarse en los supuestos y condiciones establecidos por la ley. El ejercicio de derechos ARCO es gratuito, sin perjuicio de costos de reproducción o envío legalmente aplicables. El procedimiento detallado está disponible en [[ENLACE AL PROCEDIMIENTO ARCO]] y el canal de privacidad.

La persona titular puede preguntar por la revocación del consentimiento cuando legalmente corresponda. Revocar un consentimiento no afecta necesariamente los tratamientos que deban mantenerse por obligación legal.

## 8. Cuenta, edad y acceso

ÉticaDev está previsto para personas de **18 años o más**. El registro utiliza la edad declarada por la persona solicitante, sin afirmar que exista un sistema de verificación documental de edad. En Perfil podrán realizarse los cambios autorizados por la aplicación y solicitar la eliminación de la cuenta; otros derechos se atienden por el canal ARCO.

## 9. Cambios al aviso

Las modificaciones se publicarán en [[URL O SECCIÓN ACCESIBLE DEL AVISO]] y, cuando proceda por su importancia o por cambios sustanciales en las finalidades, también mediante aviso dentro de la aplicación o a través de [[MEDIO DE NOTIFICACIÓN REAL]]. Cada versión del aviso conservará su identificador y fecha de publicación; se registrará su puesta a disposición sin confundirla con la aceptación de Términos y Condiciones ni con consentimiento para finalidades opcionales.

## 10. Más información

Para dudas sobre protección de datos: [[CORREO ARCO REAL Y OPERATIVO]]. Este documento solo debe publicarse después de comprobar que lo descrito refleja el funcionamiento real de ÉticaDev y después de aprobación del responsable.
', '28ec18b33f5aa1aa0a153737aa75704dbb8e34a7f2805c001f6074fe52e468bd', '2026-11-29T00:00:00Z', true)
ON CONFLICT (id) DO UPDATE SET tipo_documento = EXCLUDED.tipo_documento, version_documento = EXCLUDED.version_documento, contenido = EXCLUDED.contenido, hash_contenido = EXCLUDED.hash_contenido, fecha_publicacion = EXCLUDED.fecha_publicacion, activo = EXCLUDED.activo;
