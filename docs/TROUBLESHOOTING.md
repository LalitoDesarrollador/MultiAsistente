# Solución de problemas

Empieza por la app del teléfono: **Inicio** dice qué falta. Los pasos de siempre están en el [manual](MANUAL.md).

## Gemini y Duet

| Lo que ves | Qué hacer |
| --- | --- |
| «Falta activar el puente» | Teléfono: Inicio › **Puente con el reloj** › **Activar el puente**, con Wi-Fi. Si nunca lo hiciste, [vincúlalo](MANUAL.md#5-vincular-el-puente) |
| «Falta vincular la app» | [Vincular el puente](MANUAL.md#5-vincular-el-puente) |
| «El teléfono ya no reconoce la app» | La autorización caducó a los 7 días o se revocó. Vincula otra vez y [quita la caducidad](MANUAL.md#que-la-vinculación-no-caduque) |
| «Conecta el teléfono a la Wi-Fi» | Android solo deja activarlo con Wi-Fi. Después ya no hace falta |
| «Enciende "Depuración inalámbrica"» | Enciéndela tú en las opciones de desarrollador, vuelve y prueba otra vez |
| Pregunta por esta red Wi-Fi | Acepta, y marca **Permitir siempre** solo si la red es tuya. Pasa con cada red nueva |
| «No arrancó» | Deja el teléfono desbloqueado y prueba otra vez |
| «Desbloquea el teléfono» | Es así a propósito: no se puede empezar con el teléfono bloqueado |
| «Hay otra llamada en el teléfono» | Termina la llamada telefónica primero |
| «No alcanzo el teléfono» | Acércalo, mira que los dos tengan Bluetooth y que la app esté en ambos |
| «Actualiza la app del teléfono» | Teléfono y reloj llevan versiones distintas. Instala las dos de la misma |
| «No confirmé el cuelgue: revisa el teléfono» | Mira si la llamada sigue abierta en el teléfono y termínala ahí |
| «Falta el permiso de micrófono» | Toca la esfera para abrir los ajustes y concédelo |

**Se apagó sin reiniciar el teléfono.** Suele ser el modo USB: tocar «Transferir archivos» reinicia la depuración. También si apagaste la depuración USB. Actívalo otra
vez en Inicio.

**Se abre Gemini pero no empieza a escuchar.** Comprueba que Gemini Live funciona a mano en el teléfono y que está en español o inglés. Si Google cambió sus botones, hay que
actualizar los textos en el código: ver [AGENTS.md](../AGENTS.md#adaptarlo-a-otro-equipo-o-idioma).

**La respuesta sale por los auriculares.** Es a propósito cuando el teléfono tiene unos conectados por Bluetooth.

**Se corta al mandar la app al fondo u ocultarla.** Enciende sus avisos: «Live en Gemini» en Google, «Voice mode» en Claude. Si sigue, usa «A la vista».

**Para ver qué pasó**, con el cable puesto:

```powershell
powershell -ExecutionPolicy Bypass -File tools\puente.ps1 -Registro
```

Si no bajaste el repositorio, usa el `puente.ps1` de [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) dentro de la carpeta `platform-tools` y escribe `.\puente.ps1` en lugar de
`tools\puente.ps1`.

Enseña estados y tiempos, nunca lo que se dijo.

## Instalación

| Lo que ves | Qué hacer |
| --- | --- |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | La instalada tiene otra firma. Desinstálala en los dos equipos: [se pierden sus datos](INSTALLATION.md#actualizar) |
| El teléfono no ve el reloj, pero están emparejados | Las dos apps deben tener la misma firma. No mezcles una descargada con una compilada por ti |
| `adb pair` funciona y `connect` no | Son dos puertos distintos: el de conectar está en la pantalla principal de Depuración inalámbrica |
| El reloj desaparece de `adb devices` | Mantén su pantalla encendida y comprueba que sigue en la misma Wi-Fi |

## Compilar

**No encuentra `play-services-home`.** Falta el SDK de Google Home o su ruta: [cómo ponerlo](MANUAL.md#el-sdk-de-google-home-primero). La ruta es la de la carpeta que
**contiene** `com`, con barras `/`.

## Privado

**Pide una clave de API o dice que no es válida.** En el teléfono, **Privado › Clave de API › Guardar en ambos**, con el reloj cerca. Una clave recién creada puede tardar un
minuto en funcionar. Si sigue, mira en Google AI Studio que esté activa y permita la API de Gemini.

**Límite o cuota.** Es la de tu cuenta de Google. Espera un minuto; si se repite, mira tu cuota en AI Studio.

**Manos libres no me oye o tarda.** Puede necesitar más de un intento: es un fallo conocido. Es más lento que Gboard porque manda el audio. Prueba con **Gboard** y con **El reloj**
en «Quién consulta a Gemini».

**Gboard no termina solo.** Depende de la versión del teclado. Toca ✓ para enviar.

**No encuentra una app.** Di el nombre tal como aparece en el teléfono o el reloj, y añade dónde: «en mi teléfono».

**Se oye bajo.** «Reloj al máximo» y prueba otra voz. Por encima de 100 % puede distorsionar sin sonar más fuerte.

**Se borró la conversación.** Es normal tras 30 minutos sin usarla.

**«La orden llegó vencida o repetida y no la ejecuté».** Pon la hora automática en los dos: el teléfono descarta órdenes viejas por seguridad.

## Google Home

Tiene su propia tabla: [Si falla](GOOGLE_HOME_SETUP.md#si-falla).

## El altavoz en WhatsApp

En el teléfono del autor hubo llamadas en las que el icono de altavoz se activaba y la voz parecía seguir en el auricular; después funcionó, con el puente activo. No hay indicios
de que sea esta app: fuera de una llamada no deja puesto ningún desvío y no toca la ruta ni el volumen de llamada. Si te pasa, sube el volumen con el altavoz ya encendido, porque
Android guarda uno distinto para cada salida, compara con el puente apagado (`tools\puente.ps1 -Detener`) y cuéntalo.

## La app del reloj se cierra al abrirla

Pasaba cuando el motor de voz del reloj tardaba en arrancar; está corregido en la 2.4.0. Si vuelve a ocurrir, esto saca el motivo:

```powershell
adb -s ID_DEL_RELOJ shell dumpsys dropbox --print data_app_anr
```

## Pedir ayuda

En el teléfono, **Registro › Exportar diagnóstico**. **Léelo antes de compartirlo:** no lleva la clave ni audio, pero puede llevar conversaciones con Privado, porque su registro
viene encendido de fábrica.
