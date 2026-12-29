# Registro de cambios

El formato se inspira en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto
pretende utilizar [Versionado Semántico](https://semver.org/lang/es/).

## Versiones

### Asistente de instalación para la 2.5.0

Las apps son las mismas; no hay que reinstalar nada.

- **Un solo archivo para Windows** que vincula el teléfono y el reloj con un código, instala las dos apps y acompaña en los permisos, la clave y el puente. En español y en inglés.
- [Guía paso a paso](docs/GUIA_PASO_A_PASO.md) para quien no conoce ADB, y una sección en [AGENTS.md](AGENTS.md) para que un agente instale la app y guíe a la persona.
- `puente.ps1` encuentra ADB si está en la misma carpeta y viene también en Releases.

### 2.5.0 (11)

**Para actualizar desde la 2.4.0 hay que desinstalar las dos apps**, porque cambia la firma. Se pierden los ajustes, la clave de API y la vinculación del
puente; a cambio, las próximas versiones se instalarán encima.

**Nombre, icono y licencia**

- Ahora se llama **Multi Asistente** (Multi Assistant en inglés) y su icono es el anillo de hilos de la esfera de Gemini.
- Código libre con la [Apache License 2.0](LICENSE).
- Firma definitiva del proyecto en lugar de la clave de desarrollo.

**En español y en inglés**

- Se elige en el teléfono (Inicio, abajo) o en los ajustes del reloj, y vale para los dos. Cambia pantallas, avisos, dictado, voz, órdenes de Privado y respuestas.
- Las órdenes que el reloj resuelve solo tienen su propia versión en inglés, con las mismas precauciones: lo negado, condicionado o a medio entender no se ejecuta.
- [Guía rápida en inglés](docs/ENGLISH.md).

**Correcciones**

Salen de tres revisiones independientes del código.

*Gemini y Duet en el reloj*

- Una conversación de más de una hora ya no se corta sola.
- Si suena el teléfono o hay una llamada real, el puente se calla y se recupera después.
- Si falla el audio del reloj o el teléfono, la esfera lo dice en vez de quedarse esperando.
- Forzar la detención de la app del teléfono ya no la deja sin el puente: Android repite entonces el aviso de arranque y la app creía que el teléfono se había reiniciado.
- Al activar el puente, se vuelve a intentar si no arranca a la primera, y la depuración inalámbrica se apaga siempre al terminar.

*Privado*

- El equipo donde se hace algo ya no se confunde con el contenido: «llévame a la Torre del Reloj», «recuérdame cambiar la funda del teléfono»
  o «dile a Ana que estoy en el teléfono» conservan la frase entera.
- En manos libres se respeta el equipo que se nombra al hablar.
- Los recordatorios en el teléfono ya se pueden crear.
- Si Live falla con la elección automática, se abre el dictado de respaldo.
- Negar el permiso del micrófono ya no lo vuelve a pedir en bucle, y cambiar el modo de escucha desde el teléfono no enciende el micrófono del reloj.
- «Abre eso» y nombres muy cortos ya no abren otra app.
- «Enciende la luz al 50 %» o «apaga la tele en 10 minutos» los decide el modelo: antes se tomaban como el nombre de un dispositivo.
- Si el teléfono hizo algo pero no llegó su respuesta, se dice así, para no repetir la orden sin querer.

*Las dos apps*

- Perder el otro equipo a media respuesta ya no cierra la app.
- Los errores de contactos y de Poweramp explican el motivo.

**Fallos conocidos**

- En WhatsApp, la voz puede seguir en el auricular con el altavoz activado. Sin causa conocida ni indicios de que sea esta app.
- Privado, en manos libres, puede necesitar varios intentos para detectar la voz.

### 2.4.0 (9)

Primera versión con las APK en Releases. Las anteriores solo se usaron en los equipos del autor.

**Documentación**

- [Demostración interactiva](docs/demo/index.html) del reloj y el teléfono en una página web: se descarga y se abre en el navegador.
- [Manual completo](docs/MANUAL.md), guía de Google Home para tu propio cliente y [guía para agentes](AGENTS.md).

**Interfaz nueva en el reloj**

- Las tres esferas se dibujan con hilos que se mueven con la voz: anillo (Gemini), órbitas (Privado) y ondas (Duet). Quietos en pausa o si hay un error.
- **✕ para salir en las tres esferas**; durante una llamada, cuelga y sale. También se sale con Atrás o deslizando desde el borde izquierdo:
  ya no llevan a la esfera central.
- El nombre de la esfera, la hora, la página y el volumen siguen el borde de la pantalla. «Colgar» queda abajo, siempre en el mismo sitio.
- Configuración con interruptores, opciones y deslizadores; volver regresa a la esfera. Mosaicos con el dibujo de cada esfera.

**Interfaz nueva en el teléfono**

- Cuatro apartados: Inicio, Privado, Casa y Registro. Inicio dice si todo está listo o qué falta: puente, reloj, permisos o asistentes.
- Los ajustes del reloj se guardan al tocarlos; ya no hay «Aplicar configuración». Si el reloj no está cerca, se aplican cuando vuelve.
- El modo «A la vista», «Al fondo» u «Oculta» de las llamadas también se elige desde el teléfono.

**El puente se activa solo**

- Tras vincular la app una vez (`tools/puente.ps1 -Vincular`), activa el puente al reiniciar el teléfono, al actualizarse o cuando el reloj llama.
- Inicio › «Puente con el reloj»: estado, botón **Activar el puente** y qué falta si no puede.
- Avisa si la vinculación va a caducar: Android la olvida a los 7 días salvo que se cambie un ajuste de desarrollador.
- Revisado el altavoz en otras llamadas: no hay indicios de que la app lo retenga; falta observar una llamada real. Ver `docs/TROUBLESHOOTING.md`.

**Correcciones**

- La app del reloj se congelaba al abrirla si el motor de voz del sistema tardaba en arrancar (también en la 2.3.0). Ahora ese motor se atiende fuera de la pantalla.
- «Probar en el reloj» sin haber cargado los ajustes los restablecía todos.
- «Pon una alarma a las 12 de la noche» la creaba a mediodía.
- «Inicia el temporizador de 5 minutos» no creaba el temporizador.
- «Llama a Ana» podía elegir a Susana: ahora se comparan palabras, no trozos, y «mi mamá» encuentra a «Mamá».
- «Llama a Ricardo» podía marcar un número formado con las letras del nombre. Los números cortos («911», «*264») ya se pueden marcar.
- «Pon una alarma a las 12 de la mañana» la creaba a medianoche.
- La aplicación preferida del teléfono se ignoraba si otra con el mismo nombre parecía mejor candidata.
- El reloj no se enteraba de una clave de API guardada o borrada desde el teléfono hasta volver a abrir la app.
- Colgar justo al conectar podía dejar la llamada abierta 20 s, y colgar con el micrófono en pausa la daba por terminada sin comprobarlo.
- El aviso de llamada del teléfono podía quedarse puesto, y el ayudante dejaba de recoger canales tras cinco fallos seguidos.
- Si las horas del reloj y del teléfono no coinciden, el teléfono rechaza las órdenes por seguridad: el aviso ahora lo explica.
- El registro del teléfono podía perder datos si dos órdenes llegaban a la vez, y el del reloj anotaba siempre la misma versión.
- Tras dar el permiso de micrófono ya no hay que volver a tocar.
- La app, los documentos y la política decían que el diagnóstico nunca lleva conversaciones: lleva las guardadas con «Registrar
  conversaciones», también después de apagarlo, hasta que se borran los registros.

**Fallo conocido**

- El primer deslizamiento rápido desde el borde tras abrir la app del reloj puede no cerrarla; el segundo sí. La ✕ no se ve afectada.

**Al actualizar**

- Teléfono y reloj deben llevar los dos la 2.4.0. Hay que ejecutar `tools/puente.ps1 -Vincular` una vez.
- La siguiente versión debe llevar el código 11 o mayor: el 10 lo usa la copia de la 2.3.0 para volver atrás.
- Letra Roboto Flex incluida, con licencia SIL Open Font License 1.1 (`docs/licencias/OFL-Roboto-Flex.txt`).

### 2.3.0 (7)

- **La voz va por el enlace Bluetooth del reloj con el teléfono**, comprimida, y la Wi-Fi queda de respaldo. Un corte breve ya no termina la
  llamada: se recupera sola y se reenvía lo que faltó. Si el reloj desaparece, el teléfono cuelga a los 20 s.
- Corregido: el botón «Modo automático» de Configuración no se veía, y tocar el mosaico con el teclado abierto no cambiaba de esfera.
- El enlace por Bluetooth también abre con el ahorro de batería encendido o el teléfono en reposo, sin cambiar ningún ajuste.
- `puente.ps1 -Registro` muestra las últimas llamadas.
- Titulares nuevos: Gemini, Privado y Duet. Mosaico con un botón para cada uno.
- Volumen con la corona, anillo que sigue la voz y vibración al conectar, terminar o fallar.
- Opción experimental para seguir usando el teléfono durante la llamada: Gemini y Duet «al fondo» u «ocultos». De fábrica, a la vista.
- Ninguna llamada queda olvidada: identificador por llamada, vigilancia de las que aparecen tarde, silencio si no se puede colgar
  y el ayudante se recupera solo si Android lo mata.
- La esfera ya no llama si se sale o se apaga la pantalla durante la espera, ni cuando Android restaura la app.
- Se encuentra el botón de colgar en los avisos plegados de Android 17.
- `puente.ps1` ya funciona con un solo teléfono conectado sin indicar su serie, cuelga antes de detener y comprueba que el ayudante arrancó de verdad.
  También enciende y apaga el de la 2.2.0, por si hay que volver atrás.
- La siguiente versión debe llevar el código 9 o mayor: el 8 lo usa la copia de la 2.2.0 para volver atrás.

### 2.2.0 (6)

- Las esferas laterales hablan con Gemini Live y Duet del teléfono usando el micrófono y el altavoz del reloj.

### Añadido

- Control multimedia del teléfono desde el reloj y destino explícito en frases como «ponle
  play a mi teléfono». Playlists de Poweramp consultadas localmente por nombre, con tolerancia
  conservadora a errores, resolución de ambigüedad y pantalla de catálogo en el auxiliar.
- Caducidad y protección contra duplicados para las nuevas órdenes multimedia, sin servicios
  permanentes, permisos amplios de almacenamiento ni catálogo enviado automáticamente a Gemini.

- Google Home opcional: autorización e inventario en el teléfono y órdenes de voz desde el reloj.
  Las órdenes sencillas de luz, TV y enchufe se resuelven localmente, sin consultar a Gemini.
  Brillo, color y volumen se habilitan sólo si el dispositivo expone la capacidad concreta.
- Órdenes Home con espera acotada, caducidad y protección persistente contra paquetes duplicados.
  Si falta confirmación no se repite la acción ni se afirma que el dispositivo cambió.
- Descubrimiento Home espera la carga real de dispositivos, sin confundir la primera emisión
  vacía con ausencia de luces. No hay sondeo permanente ni SDK Home añadido al reloj.
- Corrección de descubrimiento: una bombilla con varios tipos compatibles se agrupa por
  endpoint en lugar de descartarse como ambigua.
- Inventario Google Home separado del control: también se muestran dispositivos sin
  herramientas implementadas, con tipo y conectividad; enchufe y TV verificados en teléfono.

- Asistente Gemini BYOK para Wear OS.
- Entrada rápida mediante Gboard y modo manos libres con detección de silencio.
- Enrutador local para comandos frecuentes y herramientas del agente.
- Alarmas, temporizadores, batería, fecha/hora, ajustes, multimedia, apps, llamadas, mensajes,
  calendario, recordatorios, lugares y navegación.
- Contexto conversacional temporal con expiración tras 30 minutos de inactividad.
- Auxiliar Android opcional para API key, configuración remota, proxy, acciones y diagnósticos.
- Tile, complicación, TTS configurable y esfera de voz reactiva.
- Métricas técnicas locales y exportación manual sin contenido de conversación.

### Correcciones y selección de modelos

- Google Home: blanco cálido/neutro/frío mediante temperatura y colores mediante tono/saturación;
  sin respaldo RGB ni ajustes de brillo añadidos al cambiar color.
- La esfera pausa su animación durante Gboard y fuera del primer plano. La protección contra
  reapertura del dictado conserva su estado al recrear la pantalla y no se consume estando pausada.

- La versión optimizada conserva `android_wear_capabilities`, consultado por nombre por
  Google Play Services. Su eliminación hacía invisible el auxiliar para el reloj en release.

- Cadena automática 3.5 Flash-Lite → 3.1 Flash-Lite; otros modelos sólo por elección manual.
- Catálogo de modelos consultable desde el teléfono y selección sincronizada con el reloj.
- Icono adaptativo del auxiliar en tonos aurora, incluido soporte para iconos temáticos.
- Cuotas temporales por modelo, cancelación de respuestas de sesiones borradas y rechazo de respuestas incompletas.
- Interpretación más estricta de horas, herramientas con contexto reciente y conexión al teléfono actualizada por petición.
- Decodificación AAC para el dictado auxiliar del teléfono y presupuesto de tiempo compartido con la consulta.

### Seguridad y privacidad

- API key cifrada con Android Keystore y AES/GCM.
- Backups deshabilitados en reloj y teléfono.
- Sin API key incluida en APK o repositorio.
- Sin servicio permanente de escucha o procesamiento en segundo plano.

### Pulido de la ruta rápida

- Inicio del dictado tras el primer cuadro, sin pausa fija de 450 ms y sin relanzarlo al regresar.
- Comandos rápidos conservadores ante negaciones, frases compuestas y destinos explícitos.
- Más sinónimos y unión de herramientas para solicitudes con varias acciones.
- Respaldo bloqueado después de iniciar una acción externa; resultado parcial explícito sin repetir acciones.
- Presupuesto conjunto de generación: 15 s para texto y 20 s para audio (sin contar dictado/codificación).
- Cancelación de consultas directas que cierra la conexión y evita reintentos abandonados.
- Métricas que incluyen intentos fallidos, dictado y arranque de lectura; sólo datos técnicos locales.
- Lectura en voz alta coordinada con inicialización, respuestas y nueva escucha.
- Desplazamiento del chat por identificador de mensaje, incluso al alcanzar 20 mensajes.
- Una falla del almacén seguro no elimina la API key; comprobación de presencia sin descifrar repetidamente.

### Pendiente antes de una distribución en tienda

- Elegir licencia pública.
- Crear firma release permanente y artefactos verificables.
- Completar y publicar la política de privacidad.
- Validar en más modelos de Wear OS.
- Decidir alcance y elegibilidad de distribución según condiciones de Gemini API.
