# Decisiones de producto y rendimiento

Por qué las cosas son como son, por fecha. Es un registro: lo de septiembre describe la versión de entonces y parte ya cambió. Manda lo más reciente, y para lo actual, el
[manual](MANUAL.md).

## Septiembre de 2026

> Superado después: Transcribe Live se integró como modo experimental, y el control de Google Home también. El puente con Gemini Live y Duet llegó en la 2.2.0.

- Conservar Gboard y la ruta directa como referencia de rapidez: el usuario confirmó respuestas
  casi inmediatas. No reabrir la automatización del último toque del teclado sin un motivo nuevo.
- No integrar Gemini Transcribe ni Transcribe Live. El dictado actual satisface al usuario y no
  desea otra capa, consumo de API o dependencia de streaming.
- Mantener manos libres y teléfono opcionales e independientes. El audio completo y el proxy
  fueron más lentos en pruebas anteriores; corregir defectos no justifica hacerlos obligatorios.
- No se encontró el motivo técnico exacto por el que se abandonó un intento antiguo de Gemini
  Live. No asumir que un modelo nuevo resuelve automáticamente aquel problema.
- Cadena automática autorizada: 3.5 Flash-Lite → 3.1 Flash-Lite. Flash 3.6/3.7/3.8 y otros modelos
  del catálogo sólo por selección manual; no hay escalamiento oculto a modelos mayores.
- Conservar contexto acotado y expiración de 30 minutos al volver. La espera se evalúa al regreso,
  sin servicio permanente de vigilancia.
- Google Home sigue pendiente como ampliación separada; abrir su app no equivale a controlar
  dispositivos. No reabrir clima como requisito de estas correcciones.

## Auditoría y correcciones

Se corrigieron alarmas que ignoraban partes de la hora, activación del límite por 429, entrada
AAC en la transcripción ya existente del teléfono, selección de herramientas en continuaciones,
destinos del teléfono obsoletos, resultados tardíos después de borrar el chat y manejo de respuestas
truncadas/razonamiento. El presupuesto remoto del auxiliar descuenta la preparación del audio.

Los diagnósticos conservados mostraban algunos turnos de audio de 30–50 segundos y consultas de
texto próximas a un segundo. No contienen la versión por evento ni el detalle de la voz, por lo
que no permiten atribuir cada demora a una causa única. Las pruebas nuevas deben medirse por
separado; no presentar esos registros históricos como resultados de la versión actual.

## Validación del 21 de septiembre de 2026

- 45 pruebas unitarias aprobadas.
- Samsung SM-S938B: 2 pruebas del decodificador AAC, 2 de catálogo/sincronización y
  1 de selección manual/automática en la interfaz aprobadas. La prueba de interfaz requirió
  despertar la pantalla; el primer intento con la pantalla bloqueada no encontró la interfaz.
- TicWatch Pro 5: comando local, consulta directa y consulta por teléfono aprobados (3 pruebas).
  Esto no equivale a validar todos los comandos ni el dictado real en ambientes ruidosos.
- Lint: 0 errores; 37 advertencias en wear y 15 en mobile, incluyendo recursos antiguos sin uso.
- Compilaciones release optimizadas instaladas como actualización en ambos dispositivos;
  inicio comprobado sin errores AndroidRuntime observados y sin bandera DEBUGGABLE.
- Icono adaptativo comprobado visualmente en el teléfono.
- Firma local de desarrollo conservada para actualizar sin perder datos. La firma permanente
  para distribución comunitaria sigue pendiente; estas APK no constituyen una publicación.
- Se recuperaron dependencias de Gradle dañadas conservando copias en la caché. No se revirtieron
  las actualizaciones de Gradle/AGP realizadas previamente por el usuario.

Pendiente de validación de campo: voz real de extremo a extremo, cuotas reales del proveedor,
sesiones prolongadas y dispositivos distintos. La presencia en el catálogo no garantiza cuota
disponible ni compatibilidad de todas las herramientas en modelos nuevos.

## Segunda auditoría: pulido de la ruta rápida (21 de septiembre de 2026)

Se implementaron los siete grupos de correcciones autorizados: enrutado conservador y más
sinónimos; no repetir acciones al cambiar de modelo; plazo compartido y métricas acumuladas;
cancelación HTTP directa; coordinación TTS/escucha; desplazamiento con historial lleno;
conservación de credenciales ante fallos del almacén seguro. La espera de 450 ms fue sustituida
por esperar al primer cuadro de pantalla. No se cambiaron los parámetros de silencio de Gboard.

La generación dispone de 15 segundos por turno de texto y 20 por turno de audio, compartidos
entre modelos/rondas. No incluye dictado ni codificación previa del audio. La cancelación de
una acción externa ya iniciada no puede deshacerla; por ello se informa el resultado parcial y
no se reinicia la orden original. Una cancelación local tampoco revierte consumo ya realizado
por el proveedor. El auxiliar mantiene su presupuesto propio; no se agregó un protocolo de
cancelación remota del teléfono.

Validación de esta iteración:

- 60 pruebas unitarias aprobadas; lint sin errores (37 advertencias wear, 15 mobile).
- 6 pruebas aprobadas en TicWatch Pro 5: cierre real de la conexión HTTP al cancelar (con
  conexión simulada controlada), preservación de credencial ilegible en almacenamiento de
  prueba aislado, rechazo de temporizador destinado al teléfono sin crearlo en el reloj,
  batería local, consulta Gemini directa y consulta por auxiliar.
- 2 pruebas de decodificación AAC aprobadas en Samsung SM-S938B.
- Medición de prueba debug desde entrada de texto hasta resultado: reloj directo 1487 ms
  (métrica interna 1381 ms); auxiliar 1936 ms (métrica interna 1916 ms). Son dos muestras,
  no promedios ni mediciones de voz de extremo a extremo; no permiten prometer esa latencia.
- Apertura real de Gboard comprobada. Al cancelar, un solo regreso y supresión del relanzamiento.
- Release optimizadas instaladas en ambos dispositivos mediante actualización, sin borrar
  claves/ajustes; arranque comprobado y ausencia de bandera DEBUGGABLE. Se mantiene la firma
  local compatible, no una publicación comunitaria definitiva.
- Sigue pendiente prueba de campo con voz real para percepción de rapidez, interrupción TTS,
  ruido y sesiones prolongadas. Las pruebas automáticas no sustituyen esa validación.

## 24 de diciembre de 2026 · Segundo plano y bloqueo (2.3.0)

- **Segundo plano:** pantalla virtual pública y confiable, creada por el ayudante. Con una privada, el acceso directo de Duet caería en
  la pantalla del teléfono. Sin `OWN_DISPLAY_GROUP`, que Android 17 anula, y sin `ALWAYS_UNLOCKED`. Se cuelga con el botón de la
  app antes de cerrar la pantalla, porque la llamada la llevan servicios que pueden sobrevivirle.
- **«Al fondo» además de «Ocultos»:** la pantalla virtual depende de partes no públicas de Android; dejar la app detrás es una función
  que las dos admiten. Si la primera falla en One UI, queda la segunda.
- **Bloqueo:** no se esquiva. Los ajustes oficiales de cada app los decide el dueño. Iniciar bloqueado queda descartado; continuar al
  bloquear depende de «Gemini en la pantalla de bloqueo» y del aviso «Voice mode» de Duet.
- **Bluetooth por Data Layer, no por manos libres:** `ChannelClient` usa el enlace que el reloj ya mantiene y no pide emparejar nada. Con
  la Wi-Fi floja la 2.2.0 no llegaba a enlazar: la voz iba solo por ahí, sin comprimir, y a los 8 s se daba por perdida.
- **El relé no descifra la voz:** el cifrado va del reloj al ayudante y la app solo pasa bytes, aunque guarda la clave para dársela al reloj.
- **Canal sin red dentro del teléfono:** eximir a la app del ahorro de batería era un ajuste fijo en el teléfono del dueño. En su lugar, el
  ayudante espera en una llamada al proveedor de la app y recoge un par de sockets. Una app no puede conectarse a un socket local de ADB
  (SELinux) ni ADB observar su proveedor; esto sí está permitido. A cambio, la app queda cargada en memoria.
- **Colgar no se da por hecho:** si el botón no funciona se mantiene el desvío y la app oye silencio, en vez de cerrarla a la fuerza.

## 25 de diciembre de 2026 · Interfaz nueva (2.4.0)

- **Salir es salir:** antes, Atrás en una esfera lateral llevaba al centro y el dueño no encontraba cómo cerrar. Ahora la ✕, Atrás y
  deslizar desde el borde izquierdo cierran la app desde las tres. El gesto lo lleva la app (`SeCierraDeslizando`), no el sistema:
  con los dos a la vez, pasar de Duet a Privado cerraba la app a veces.
- **Dibujo con hilos, no con imágenes:** el mismo código (`core/.../dibujo`) sirve para el reloj, el teléfono y los mosaicos.
- **Ajustes por `DataItem`:** se guardan al tocarlos y llegan aunque el reloj no esté cerca. Los mensajes directos se perdían.
- **El registro de conversaciones se explica, no se borra solo:** el dueño lo usa para depurar. Los textos ya no dicen que no existe.
- **Interlíneas:** en Compose, un texto curvo de Wear o un campo de texto de Material cierran la app si mezclan `em` y `sp`.
- **La ✕ también arrastra:** está encima del paginador y le quitaba el gesto. Mueve la esfera ella misma, con su propio cálculo de dónde
  quedarse: el del paginador recuerda el último gesto que vio y un toque que resbala podía cambiar de esfera y llamar.
- **Ajustes, gana el último que llega:** un cambio pendiente del teléfono puede pisar otro más reciente hecho en el reloj. No se comparan
  horas porque las de los dos equipos pueden no coincidir, y entonces se perderían cambios buenos.

## 28 de diciembre de 2026 · El puente se activa solo (2.4.0)

- **La app entra en la depuración de su propio teléfono**, como hace Shizuku. Es la única vía sin root: solo ADB puede arrancar procesos `shell`.
- **La clave se crea en el teléfono y la acepta el dueño** en el aviso oficial de Android. `adb pair` no servía: en Windows vincula siempre la clave
  habitual de la computadora, y copiar esa al teléfono sería peor.
- **Sin renovación automática:** entrar por la depuración inalámbrica no alarga los 7 días de la autorización. Se podría renovar reiniciando ADB en su
  puerto de red, pero cortaría el puente y abriría ese puerto. Se avisa del ajuste oficial y decide el dueño.
- **Trabajo urgente al arrancar:** con ahorro de batería, un trabajo normal no recibe red y el puente no se activaba.
- **La depuración inalámbrica no se queda encendida:** solo los segundos que hacen falta, salvo que ya lo estuviera.

## 28 de diciembre de 2026 · Español e inglés (2.5.0)

- **El español es la clave del diccionario.** Los avisos viajan entre equipos en español, y con ellos se decide qué enseñar; se traducen solo al enseñarlos o
  leerlos. Así un teléfono y un reloj en momentos distintos nunca se malinterpretan. `DiccionarioTest` comprueba que no falte ningún inglés.
- **Un solo idioma para los dos equipos**, el último elegido. Sin elegir, español si el sistema está en español; si no, inglés.
- **El nombre de la app sigue al sistema**, no al selector: Android no deja cambiar la etiqueta del lanzador desde la app.
- **Las órdenes en inglés tienen su propio enrutador**, sin tocar el español. Ante la duda no ejecuta: lo decide el modelo.
- **Las instrucciones y herramientas del modelo siguen en español**, con la orden añadida de contestar en inglés: hay un solo juego que mantener.
