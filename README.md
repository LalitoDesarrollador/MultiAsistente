# Multi Asistente para Wear OS

Habla desde el reloj con **Gemini Live** y con **Duet** (la conversación de voz de Claude) del teléfono, y con
**Privado**, un asistente propio que usa tu clave de la API de Gemini.

<p align="center"><img src="docs/demo/demo.webp" width="640" alt="Animación del reloj con las esferas Privado, Gemini y Duet, junto a la app del teléfono con el aviso «Todo listo»"></p>

## Pruébala sin instalar nada

Hay una **demostración interactiva** de cómo se ve y se maneja la app ya instalada: un reloj y un teléfono que se tocan, con sus pantallas, sus
ajustes y sus avisos de error.

1. Abre [docs/demo/index.html](docs/demo/index.html) y pulsa el botón de descargar (**Download raw file**). GitHub no la muestra: solo enseña su código.
2. Abre el archivo descargado con tu navegador, en la computadora o en el teléfono. Es un solo archivo y funciona sin internet.

Es una página web hecha con los mismos dibujos y textos de la versión 2.5.0, con datos inventados. No escucha, no se conecta a nada, no guarda nada y
no pide tu clave. Las imágenes de esta página salen de ella, no de un dispositivo.

<p align="center"><img src="docs/demo/telefono.webp" width="820" alt="Las cuatro pestañas de la app del teléfono: Inicio, Privado, Casa y Registro"></p>

## La verdad sobre este proyecto

Es una aplicación que hice para mi teléfono, un Samsung Galaxy S25 Ultra, y mi reloj, un TicWatch Pro 5, y en mis dispositivos funciona. La dejo
abierta por si a alguien más le puede servir. Y si no, ya tienes un proyecto iniciado para que lo modifiques con tus propios agentes o lo adaptes a
tus propios dispositivos.

## Recomendación personal

Si ya cuentas con algún agente de inteligencia artificial, como los de Gemini dentro de Antigravity, los de Codex o los de Claude, te recomiendo
pedirle que revise este repositorio, descargue los archivos y los adapte a tus dispositivos personales, para que funcione mejor y pueda corregir
algún detalle. En el Galaxy S25 Ultra y el TicWatch Pro 5 está probado que funciona.

Puedes copiarle esto:

```text
Revisa este repositorio y ayúdame a usarlo y adaptarlo a mis dispositivos:
https://github.com/LalitoDesarrollador/MultiAsistente

1. Lee primero README.md, AGENTS.md y docs/MANUAL.md.
2. Pregúntame el modelo y la versión de Android de mi teléfono y de mi reloj, el idioma del teléfono y qué funciones quiero usar.
3. Descarga los archivos y, antes de cambiar nada, explícame qué funcionaría tal cual, qué habría que adaptar y qué no se ha probado en equipos
   como los míos.
4. Pídeme permiso antes de instalar algo, vincular el puente, activar la depuración o cambiar cualquier ajuste de mis dispositivos.
5. No escribas mi clave de API en el código, en documentos ni en registros, y no la subas a ningún sitio. La pondré yo en la app.
6. Haz los cambios de uno en uno, compila, pasa las pruebas y dime con franqueza qué comprobaste y qué no.
```

«Probado» quiere decir eso: en esos dos equipos. [Lo que no se ha probado](docs/SUPPORTED_DEVICES.md#lo-que-no-se-ha-probado) está en su propia lista.

> **In short (English):** Wear OS + Android app that turns the watch into the microphone and speaker for Gemini Live and Claude's Duet voice mode
> running on the phone, plus a bring-your-own-key Gemini assistant. Built for one Galaxy S25 Ultra and one TicWatch Pro 5, and it works there; nothing
> else has been tested. The app and its voice commands are in English and Spanish (you choose in Settings); the documentation is in Spanish, with an [English quick start](docs/ENGLISH.md). No root, but the bridge needs a one-time ADB pairing.
> **To install,** download `Instalar-MultiAsistente-2.5.0.exe` from Releases: a guided Windows installer, in English too.
> Unofficial: not affiliated with Google, Anthropic, Samsung or Mobvoi. **Interactive demo:** download [docs/demo/index.html](docs/demo/index.html)
> and open it in your browser. **Personal recommendation:** if you use an AI coding agent (Gemini in
> Antigravity, Codex, Claude), ask it to review this repository, download it and adapt it to your own devices; it should start with [AGENTS.md](AGENTS.md).

## Qué hace

| Esfera | Con quién hablas | Qué necesita |
| --- | --- | --- |
| **Gemini** (izquierda) | Gemini Live, en la app de Google de tu teléfono | Las dos apps y el puente activado |
| **Privado** (centro) | Un asistente propio del reloj | Una clave de la API de Gemini |
| **Duet** (derecha) | La conversación de voz de la app de Claude de tu teléfono | Las dos apps y el puente activado |

- El reloj pone el micrófono y el altavoz; la conversación ocurre en las apps oficiales del teléfono, con tu cuenta.
- La voz va cifrada por Bluetooth, con la Wi-Fi de respaldo. Un corte breve no termina la llamada.
- Privado pone alarmas y temporizadores, abre apps, prepara llamadas y mensajes, controla música, Poweramp y mapas, y contesta preguntas.
- Opcional: luces, enchufes y televisores de Google Home por voz. Solo si compilas la app tú mismo.
- En **español o inglés**: se elige en los ajustes del teléfono o del reloj y cambia las pantallas, el dictado, las órdenes y las respuestas de Privado.

## Qué no hace

- **No salta el bloqueo del teléfono.** Para empezar a hablar con Gemini o Duet hay que desbloquearlo.
- **No funciona sin preparación.** El puente necesita vincularse una vez desde una computadora con Windows.
- **No escucha en segundo plano** ni tiene palabra de activación.
- **Privado** no da el clima ni usa tu ubicación, y no envía mensajes ni inicia llamadas por su cuenta: los deja listos para que tú confirmes.

Gemini es otra cosa: se abre en su modo **«Tareas»**, que puede actuar en tu teléfono. Lo que haga ahí lo decide la app de Google, no esta.

## Qué necesitas

- Un teléfono y un reloj Wear OS con Android 11 (API 30) o posterior, emparejados entre sí. El puente con Gemini y Duet está escrito para Android 14
  (API 34) o posterior en el teléfono. Cumplirlo no garantiza que funcione: mira [en qué se ha probado](docs/SUPPORTED_DEVICES.md).
- Una computadora con Windows 10 u 11 para instalar y para vincular el puente, una sola vez.
- Para Gemini y Duet: sus apps oficiales instaladas en el teléfono, con tu sesión iniciada.
- Para Privado: una [clave de la API de Gemini](https://aistudio.google.com/apikey).

## Cómo instalarla

### Con un agente

Si ya usas un agente de inteligencia artificial que pueda trabajar en tu computadora, **es lo que recomiendo**: lo hace casi todo y te va diciendo qué aceptar.
Cópiale esto:

```text
Ayúdame a instalar Multi Asistente en mi teléfono y mi reloj, sin cambiar el código:
https://github.com/LalitoDesarrollador/MultiAsistente

Lee AGENTS.md, sobre todo «Si te pidieron instalarlo», y guíame paso a paso. Dime antes de cada paso qué va a pasar, qué aviso va a salir, en qué
equipo y qué tengo que marcar. No me pidas mi clave de API ni contraseñas: las escribo yo.
```

### Sin agente: el asistente de instalación

No necesitas saber de computadoras. Descarga de [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) el archivo **`Instalar-MultiAsistente-2.5.0.exe`** y ábrelo en
Windows 10 u 11. Trae todo dentro: vincula tu teléfono y tu reloj por Wi-Fi con un código de seis números, instala las dos apps y te acompaña en los
permisos, la clave y el puente.

<p align="center"><img src="docs/imagenes/asistente.webp" width="820" alt="El asistente de instalación en el paso «Tu teléfono»: los pasos a la izquierda, las instrucciones en el centro y un dibujo de lo que hay que tocar"></p>

El asistente se probó en emuladores y por partes; **de principio a fin, con equipos reales, todavía no**. Si algo no te cuadra, cuéntalo en un Issue.

Windows avisará de que no conoce al autor, porque el archivo no está firmado. Si tienes dudas, pídele a tu agente que revise el código: está en
[`tools/instalador`](tools/instalador), y con `armar.ps1` puedes hacer tu propio `.exe`. La **[guía paso a paso](docs/GUIA_PASO_A_PASO.md)** dice qué hacer con ese aviso, qué tener
listo antes de empezar y cómo hacerlo todo **a mano** si el asistente no te sirve.

Si usas Gemini o Duet, **deja encendida la depuración USB del teléfono**: sin ella el puente se apaga. [Qué implica](docs/MANUAL.md#6-la-depuración-y-los-7-días).

Las APK descargadas sirven para todo menos Google Home, que Google autoriza por firma: para eso hay que
[compilar](docs/MANUAL.md#4-compilar-tu-propia-versión) con la tuya.

## Documentación

| Documento | Para qué |
| --- | --- |
| **[Manual completo](docs/MANUAL.md)** | Todo: instalar, vincular, usar, configurar, privacidad y problemas |
| **[Guía paso a paso](docs/GUIA_PASO_A_PASO.md)** | Instalarla de principio a fin sin saber de computadoras |
| [Instalación](docs/INSTALLATION.md) | La versión corta, para quien ya conoce ADB: comprobar, instalar, actualizar y desinstalar |
| [English quick start](docs/ENGLISH.md) | Instalarla y lo esencial, en inglés |
| [Lo que le puedes pedir](docs/USER_GUIDE.md) | Frases para Privado, música, casa y teléfono |
| [Google Home](docs/GOOGLE_HOME_SETUP.md) | Crear tu cliente en Google Cloud y conectar tu casa |
| [Solución de problemas](docs/TROUBLESHOOTING.md) | Mensajes de la app y qué hacer |
| [Cómo funciona el puente](docs/PUENTE_ESFERAS.md) · [Arquitectura](docs/ARCHITECTURE.md) · [Decisiones](docs/DECISIONS.md) | Para quien vaya a tocar el código |
| [AGENTS.md](AGENTS.md) | Punto de entrada para agentes de programación |
| [Privacidad](docs/PRIVACY_POLICY.md) · [Seguridad](SECURITY.md) · [Cambios](CHANGELOG.md) · [Contribuir](CONTRIBUTING.md) | |

## Antes de vincular el puente

La app vinculada puede hacer en tu teléfono lo mismo que una computadora autorizada por ADB. Es lo que permite el puente sin root, y también un
permiso muy amplio. Lee [el coste de seguridad](docs/MANUAL.md#coste-de-seguridad) y decide si te compensa. Privado funciona sin vincular nada.

## Aviso

Proyecto personal y no oficial. No está afiliado, patrocinado ni respaldado por Google, Anthropic, Samsung, Mobvoi ni Poweramp. Gemini, Wear OS,
Google Home, Claude y las demás marcas son de sus dueños. El puente depende de los textos y del comportamiento de las apps oficiales: una
actualización de cualquiera de ellas puede romperlo.

## Licencia

[Apache License 2.0](LICENSE): puedes usarla, modificarla y compartirla, también dentro de otros proyectos, si conservas los avisos de [NOTICE](NOTICE) y
señalas tus cambios. Se entrega tal cual, sin garantías. No incluye permiso sobre las marcas de otros. [Qué significa en la práctica](docs/LICENSING.md).

La letra Roboto Flex incluida tiene su propia licencia, la [SIL Open Font License 1.1](docs/licencias/OFL-Roboto-Flex.txt).
