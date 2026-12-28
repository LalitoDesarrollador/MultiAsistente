# Guía para agentes de programación

Aplicación Android y Wear OS en Kotlin y Java. El reloj habla con Gemini Live y Duet del teléfono mediante un puente con permisos de ADB, y lleva además un
asistente propio («Privado») con clave de la API de Gemini. Hecha y probada en **un** Galaxy S25 y **un** TicWatch Pro 5.

Si existe `AGENTS.local.md`, léelo también: son instrucciones del dueño de esa copia.

## Si te pidieron adaptarlo a los equipos de alguien

1. **Lee** [README](README.md), este archivo y el [manual](docs/MANUAL.md). Mira [lo probado y lo que no](docs/SUPPORTED_DEVICES.md).
2. **Pregunta** a la persona:
   - modelo y versión de Android del teléfono y del reloj, e **idioma del teléfono**;
   - qué quiere usar: Gemini, Duet, Privado, Google Home, Poweramp;
   - si tiene computadora con Windows y si acepta [lo que implica el puente](docs/MANUAL.md#coste-de-seguridad).
3. **Di qué camino le toca:**
   - teléfono con Android 14 o posterior, en español o inglés, y sin Google Home: probar primero con las APK de Releases, sin cambiar nada;
   - quiere Google Home, otro idioma o arreglar algo: compilar;
   - teléfono con Android 11 a 13: Privado puede servir; el puente no está escrito para esas versiones.
4. **Explica qué habría que adaptar antes de cambiar nada**, distinguiendo lo que sabes de lo que supones. La tabla está [más abajo](#adaptarlo-a-otro-equipo-o-idioma).
5. **Pide permiso** antes de instalar o desinstalar, vincular, activar la depuración, cambiar ajustes, reiniciar o empezar llamadas. Desinstalar borra su clave y sus ajustes.
6. **La clave de API la escribe la persona en la app.** No la pidas en el chat ni la pongas en el código, en Gradle, en pruebas o en registros.
7. **Cambia una cosa cada vez**, compila, pasa las pruebas y compruébalo en el equipo real. Di qué comprobaste y qué no.

## Estructura

| Módulo | Qué contiene |
| --- | --- |
| `core` | Protocolo del puente (`puente/`: cifrado, voz, reconexión), red de Gemini, mensajes entre equipos, clave cifrada, dibujo de las esferas |
| `mobile` | App del teléfono (`ui/`), ayudante y activación del puente (`puente/`), Google Home (`home/`), música (`media/`), órdenes del reloj (`proxy/`) |
| `wear` | Esferas y ajustes (`presentation/`), asistente y herramientas (`agent/`), mosaicos (`tile/`) |
| `tools/puente.ps1` | Vincula, activa y revisa el puente desde Windows |
| `tools/demo/` | Fuentes de la demostración web. Si cambias la interfaz o sus textos, actualízalas y ejecuta `python tools/demo/build.py`: crea `docs/demo/index.html` |

Más en [Arquitectura](docs/ARCHITECTURE.md) y [Cómo funciona el puente](docs/PUENTE_ESFERAS.md). El porqué de las cosas, en [Decisiones](docs/DECISIONS.md).

## Compilar y probar

JDK 21, SDK de Android 37.1 (y 36.1 para `core`). **`mobile` no compila sin el SDK de Google Home**, que la persona debe descargar con su cuenta:
[cómo ponerlo](docs/MANUAL.md#el-sdk-de-google-home-primero). No lo subas al repositorio.

```powershell
.\gradlew.bat :core:testDebugUnitTest :mobile:testDebugUnitTest :wear:testDebugUnitTest
.\gradlew.bat :mobile:assembleDebug :wear:assembleDebug
```

En macOS y Linux, `./gradlew`. La compilación debería ser igual, pero no se ha comprobado ahí.

- Las dos APK, con la **misma firma** y la misma versión. Con firmas distintas, los equipos no se comunican.
- Las pruebas de `androidTest` se escribieron para los equipos del autor. Algunas dependen de Poweramp, de una clave o de Google Home: lee cada una antes de lanzarla.
- `wear/src/debug` y `mobile/src/debug` tienen una `GaleriaActivity` que dibuja las pantallas sin conexión: útil para revisar el diseño en un emulador.
- Un emulador no sirve para validar el puente con Gemini o Duet de verdad.

## Lo que no hay que cambiar sin volver a medir

- **El orden de `Sesion.java`:** desviar la salida → abrir la app → esperar 1,8 s con su micrófono → sustituirlo → colgar → retirar los desvíos. Duet no se puede
  desviar una vez empezado, y sustituir el micrófono antes de tiempo atasca la app.
- **`Canal.Compuerta`:** manda silencio mientras suena la respuesta y 0,5 s más. Sin ella, el asistente se contesta a sí mismo.
- **`FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES`:** sin eso se apagan los servicios de accesibilidad de la persona.
- **El bloqueo del teléfono:** no se usa `ALWAYS_UNLOCKED` ni nada que lo salte. Es una decisión, no un olvido.
- **El motor de voz del reloj**, siempre fuera del hilo de la pantalla: en él congelaba la app.
- **`res/raw/com_oficial_gemini_keep.xml` y `keepRules/`:** sin esas reglas, la versión optimizada deja de encontrar el teléfono o el ayudante.
- **`applicationId`:** el puente, el script, Google Home y las actualizaciones dependen de `com.oficial.gemini`. Si lo cambias, cámbialo en todos: búscalo en el código y en `tools/`.
- **Los reintentos:** una acción que quizá ya se ejecutó (luz, mensaje, llamada) no se repite sola.

## Adaptarlo a otro equipo o idioma

| Qué | Dónde |
| --- | --- |
| Textos que el puente busca en Gemini («Tareas», «Abrir Gemini Live») | `TAREAS` y `ABRIR_LIVE` en `mobile/.../puente/Ayudante.java` |
| Textos del botón de colgar | `BOTONES` en `mobile/.../puente/Pantalla.java` |
| Paquetes de Gemini y Duet, enlace de Live | `GEMINI`, `DUET` y `ENLACE_GEMINI` en `Ayudante.java` |
| Lo que depende del sistema del teléfono | Clase `Samsung` en `Ayudante.java`, que implementa `Sesion.Telefono`; `Tareas.java` y `PantallaOculta.java` |
| Tiempos de espera | Constantes de `Sesion.java` |
| Órdenes de voz locales | `wear/.../agent/FastCommandRouter.kt` (español), `EnglishCommandRouter.kt` (inglés) y `core/.../proxy/HomeVoiceCommand.kt` |
| Instrucciones del asistente y herramientas | `wear/.../agent/AgentEngine.kt` y `WearToolRegistry.kt` |
| Modelos y precios estimados | `core/.../network/GeminiModelPolicy.kt` y `wear/.../presentation/UsageMeter.kt` |
| Tamaño de la pantalla del reloj | `wear/.../presentation/Piezas.kt`: las medidas son las de 233 dp y se escalan |
| Textos de la interfaz | En español dentro de `tr("…")`; su inglés, en `core/.../idioma/Ingles.kt`. Un tercer idioma pide otro diccionario, su enrutador de órdenes y una opción en `Idioma.kt` |

**Para diagnosticar el puente en un teléfono nuevo**, por este orden: `tools\puente.ps1` sin vincular; `-Estado`; una llamada con «A la vista» y el teléfono desbloqueado;
`-Registro`, que dice en qué paso se quedó; y `adb logcat -s Puente`.

## Normas

- Interfaz y documentos en español claro. Los textos de la app, cortos y con su inglés: los avisos se crean en español y se pasan por `traducir()` solo al enseñarlos o leerlos.
- Código escueto: sin capas, dependencias ni ajustes que nadie pidió. Sin servicios permanentes ni sondeos.
- Nada de voz, texto de conversaciones, claves, nombres de dispositivos o direcciones en registros nuevos.
- Nunca en Git: `local.properties`, `google-home-sdk.properties`, claves de firma, claves de API, el SDK de Google Home o APK.
- Si cambias cómo se usa algo, actualiza el [manual](docs/MANUAL.md) y el [registro de cambios](CHANGELOG.md).
