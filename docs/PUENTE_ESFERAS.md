# Cómo funciona el puente con Gemini y Duet

Para usarlo, vincularlo o arreglarlo, ve al [manual](MANUAL.md#5-vincular-el-puente). Esto es para quien vaya a tocar el código.

En el código, los fondos y las notas usan los nombres antiguos: Eclipse es Gemini, Órbita es Privado y Seda es Duet. Los perfiles de manos libres por Bluetooth
(HFP/SCO) se probaron y se descartaron: Gemini no mantiene la conversación al pasar a esa ruta y Duet la bloquea.

## Activación

El ayudante necesita los permisos de ADB y se apaga al reiniciar el teléfono o al cambiar el modo USB, porque Android cierra entonces lo que se arrancó desde la depuración.
Una app no puede arrancarlo por sí misma. Vinculada una vez, esta (`Activador.kt`, `AdbLocal.kt`, `ActivarJob.kt`):

1. enciende la depuración inalámbrica de su propio teléfono, si estaba apagada;
2. entra en ella con su clave, que la persona aceptó al vincular;
3. arranca el ayudante y deja la depuración como estaba. Son unos 5 s.

- Lo hace al arrancar el teléfono, al actualizarse, cuando el reloj llama y con el botón. Necesita la depuración USB encendida y Wi-Fi en una red permitida.
- El ayudante usa como código el APK instalado: tras actualizar la app hay que arrancarlo otra vez.
- Usar la depuración inalámbrica **no** renueva los 7 días de la autorización (medido en Android 17).
- En reposo espera sin sondear: no gasta CPU ni red, aunque la app del teléfono sigue cargada (unos 50 MB).

## Cómo funciona

1. `mobile/.../puente/Ayudante.java` corre como `shell` con `app_process`, usando el propio APK instalado como código. Escucha
   en un puerto al azar con una clave nueva en cada arranque y los entrega a `PuenteProvider`, que solo acepta a ADB.
2. El reloj (`LlamadaPuente.kt`) pide esos datos por Wear Data Layer (`PuenteService`) y abre la voz por el primer camino que conteste:
   - **Bluetooth**: un canal de Data Layer hasta la app del teléfono, que pasa los bytes al ayudante por `127.0.0.1` sin descifrarlos
     (`PuenteRele.kt`, con un servicio en primer plano mientras dura). Wear OS decide el transporte: prefiere Bluetooth, pero puede usar otro.
     Con el ahorro de batería, la app inactiva o el teléfono en reposo, Android le corta la red a la app, incluso hacia `127.0.0.1`. Entonces
     el ayudante, que espera en una llamada a `PuenteProvider`, recoge de ahí un canal que no usa la red.
   - **Wi-Fi**, de respaldo: directo al ayudante, si los dos están en la misma red. Sale 2 s después, o antes si el primero falla.
   Todo va cifrado con AES-GCM de punta a punta (`core/.../puente/Canal.java`); sin la clave no se acepta la conexión.
3. La voz va comprimida 4:1 (ADPCM, `Voz.java`), en tramas numeradas de 40 ms con acuse: unos 40 kbit/s en vez de 264. Tras un corte,
   `Enlace.kt` vuelve a conectar por el camino que conteste y reenvía lo que faltó, hasta 6 s de voz. Lo más viejo se descarta.
4. `Sesion.java` ordena la llamada: desviar la salida → abrir la app → esperar 1,8 s con su micrófono → sustituirlo por el del
   reloj → colgar → retirar los desvíos. Es la pieza con más pruebas (`SesionTest`): evita que quede una llamada abierta.
5. Al colgar se pulsa el botón propio de la app, en su pantalla o en su aviso, nunca el de otra. Con una llamada telefónica en
   curso no se toca nada. Si el reloj desaparece, el teléfono cuelga a los 20 s.

### Lo que no hay que cambiar sin volver a medir

- **Duet**: su salida va por la vía rápida de Android (AAudio), que no lleva su nombre. Hay que desviarla **antes** de que empiece
  la llamada; por eso, si ya estaba en llamada, se cuelga y se reabre.
- **Micrófono**: sustituirlo antes de que la app abra el suyo la atasca.
- **Eco**: la cancelación del reloj no basta; Gemini transcribía sus propias frases. `Canal.Compuerta` envía silencio mientras
  suena la respuesta y 0,5 s más.
- **Gemini** no ofrece un enlace directo a Live: se abre su pantalla y se pulsan «Tareas» y «Abrir Gemini Live» por su texto. Si
  Google cambia esos textos, hay que actualizarlos en `Ayudante.java`.
- `UiAutomation` se conecta con `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES` para no apagar los servicios de accesibilidad.

## La app al fondo u oculta (experimental)

- **Al fondo:** la app se abre y se manda detrás de lo que hubiera (`Tareas.java`). La llamada sigue en su servicio, algo que Gemini y Duet admiten.
- **Oculta:** el ayudante la abre en una pantalla virtual (`PantallaOculta.java`) y descarta la imagen sin mirarla. Abrir la misma app en el teléfono puede traerse la conversación
  a su pantalla.
- Las dos apps cortan la conversación fuera de su pantalla si sus avisos están apagados: «Live en Gemini» y «Voice mode».

## Lo que no toca

La app no cambia el modo de audio, la ruta ni el volumen **de llamada**; solo el de medios, y si se le pide. Los desvíos afectan nada más que a Gemini y Duet, y se retiran al colgar o
si el ayudante muere. Se comprobó en un emulador con Android 17 y llamadas simuladas; el emulador no permite comprobar el cambio de salida entre auricular y altavoz.

## Teléfono bloqueado

- **Empezar** una llamada con el teléfono bloqueado: no hay vía. Google lo dice en su ayuda y Duet pide desbloquear. El puente enciende la pantalla, pide desbloquear y espera 30 s.
- **Seguir** una llamada al bloquear: las dos apps lo prevén, según la ayuda de Google y lo observado en las apps. Falta comprobarlo en un equipo real.
  - Gemini: Configuración › «Gemini en la pantalla de bloqueo» › «Usa Gemini sin desbloquear el dispositivo». Apagado, Live se corta.
  - Duet: el aviso «Voice mode» debe poder verse en la pantalla de bloqueo. «Allow while this phone is locked» es otra cosa: decide
    qué puede **hacer** Claude con el teléfono bloqueado, no si la llamada sigue.
- El bloqueo no se esquiva. A propósito no se usa `ALWAYS_UNLOCKED`: quitaría el bloqueo dentro de la pantalla virtual, así que
  quien tenga el reloj podría usar un agente con acceso al teléfono.

## Ninguna llamada olvidada

- Cada llamada lleva un identificador: un aviso o un cierre atrasado no afecta a la siguiente. Si la anterior aún intentaba reconectar,
  se le dice que terminó y no se le deja tomar el canal.
- Si la app abre la llamada tarde, cuando ya se había dado por fallida, se cuelga (se vigila 30 s).
- Si no se puede colgar, la app **sigue oyendo silencio**; nunca recupera el micrófono del teléfono. Se avisa y se sigue intentando.
- Si Android mata al ayudante en plena llamada, vuelve a arrancar solo, lo sabe por `/data/local/tmp/puente.llamada` y la cuelga.
- Una llamada oculta que no tenga ni botón ni aviso a mano se termina quitando su ventana, como al deslizarla en las recientes.
  Solo se quita la que está en la pantalla oculta.

## Privacidad

No se guarda ni registra audio ni texto. El registro (`logcat -s Puente` y `/data/local/tmp/puente.log`, hasta 500 KB) contiene estados,
volumen y tiempos, sin direcciones de red; el archivo solo lo puede leer ADB. La clave se guarda en los datos privados de la app del
teléfono y deja de servir cuando el ayudante se detiene.

Riesgo aceptado: el mosaico y los accesos directos abren la app por una actividad pública, así que otra app **instalada en el reloj** podría
abrir una esfera y empezar una llamada. Se vería en la pantalla del reloj, se cuelga al salir y esa app no recibe el audio.

Otro riesgo aceptado: el puerto del ayudante lo puede tocar cualquier app **instalada en el teléfono**. Sin la clave no puede oír ni hablar,
pero sí estorbar mientras se abre el enlace. Cerrarlo del todo obligaría a dejar el camino de Wi-Fi.
