# Manual completo

Versión 2.5.0. Está escrito para leerse de principio a fin, para saltar a un apartado o para dárselo a tu agente. Si tienes uno, empieza por la
[recomendación personal](../README.md#recomendación-personal): trae un mensaje listo para copiar.

Cuando dice **probado**, se refiere a un Samsung Galaxy S25 Ultra (Android 17, One UI 9) y un TicWatch Pro 5 (Android 13), los únicos equipos en los que se
ha usado de verdad. Lo que no se ha podido comprobar lo dice, y está reunido en [Compatibilidad](SUPPORTED_DEVICES.md#lo-que-no-se-ha-probado).

## Índice

1. [Qué es y cómo funciona](#1-qué-es-y-cómo-funciona)
2. [Qué necesitas](#2-qué-necesitas)
3. [Instalar las APK](#3-instalar-las-apk)
4. [Compilar tu propia versión](#4-compilar-tu-propia-versión)
5. [Vincular el puente](#5-vincular-el-puente)
6. [La depuración y los 7 días](#6-la-depuración-y-los-7-días)
7. [Las tres esferas](#7-las-tres-esferas)
8. [Gemini y Duet](#8-gemini-y-duet)
9. [Privado](#9-privado)
10. [Lo que le puedes pedir a Privado](#10-lo-que-le-puedes-pedir-a-privado)
11. [Google Home](#11-google-home)
12. [Poweramp y aplicaciones](#12-poweramp-y-aplicaciones)
13. [La app del teléfono](#13-la-app-del-teléfono)
14. [Permisos](#14-permisos)
15. [Privacidad y seguridad](#15-privacidad-y-seguridad)
16. [Si algo falla](#16-si-algo-falla)
17. [Quitarlo todo](#17-quitarlo-todo)
18. [Para agentes y para quien quiera adaptarla](#18-para-agentes-y-para-quien-quiera-adaptarla)

## 1. Qué es y cómo funciona

Son dos aplicaciones con el mismo nombre, una en el reloj y otra en el teléfono. En el reloj hay tres esferas, y no funcionan igual:

- **Gemini y Duet son un puente.** La conversación ocurre en las apps oficiales de tu teléfono, con tu cuenta. El reloj solo hace de micrófono y de
  altavoz. No usan la clave de la API ni guardan lo que dices en esta app.
- **Privado es un asistente propio.** Va del reloj a la API de Gemini con **tu** clave. No tiene acceso a tu cuenta de Gemini, a tus chats ni a sus
  extensiones, y no necesita el puente.

El puente existe porque Android no deja que una app normal cambie el micrófono de otra. Lo hace un pequeño ayudante en el teléfono con los
permisos de ADB, la herramienta de depuración de Android. De ahí salen casi todas las particularidades de este manual: vincular una vez con una
computadora, dejar encendida la depuración USB y el plazo de 7 días.

## 2. Qué necesitas

| Para… | Hace falta |
| --- | --- |
| Instalar | Teléfono y reloj Wear OS con Android 11 (API 30) o posterior, emparejados; una computadora con ADB |
| Gemini | La app de Google y Gemini en el teléfono, con tu sesión y Gemini Live disponible |
| Duet | La app de Claude en el teléfono, con tu sesión y la conversación de voz disponible |
| El puente | Android 14 (API 34) o posterior en el teléfono: para eso está escrito, y solo se ha probado en Android 17. Una computadora con Windows, una vez, y Wi-Fi |
| Privado | Una clave de la API de Gemini e internet |
| Google Home | [Compilar la app](#4-compilar-tu-propia-versión) y un proyecto propio en Google Cloud |
| Playlists | Poweramp en el teléfono |

### Idioma

La app está en **español e inglés**. Al instalarla usa el del sistema: español si lo tienes en español y, si no, inglés. Para elegirlo:

- En el teléfono: **Inicio**, abajo del todo, «Idioma · Language».
- En el reloj: ajustes, «Idioma · Language».

Es el mismo para los dos y manda la última elección; si el reloj no está cerca, le llega cuando vuelve. Cambia las pantallas, el dictado, la voz que lee, las
órdenes de Privado y el idioma en que contesta. Con la app en inglés, las órdenes se dicen en inglés. No cambia:

- El idioma de Gemini y de Duet, que lo deciden sus apps.
- El nombre de la app en la lista de aplicaciones (Multi Asistente o Multi Assistant), que sigue al idioma del sistema.
- La voz del reloj, si no tiene instalada una en ese idioma. Al cambiar de idioma se vuelve a la voz automática.

Para abrir Gemini, el puente busca en la pantalla los textos «Tareas» y «Abrir Gemini Live», o sus
equivalentes en inglés. Con el teléfono en otro idioma no los encontrará.

**Sin comprobar:** `puente.ps1` en macOS o Linux, y qué planes o países dan acceso a Gemini Live y a Duet. Eso lo deciden Google y Anthropic.

## 3. Instalar las APK

Lo más fácil es el **asistente de instalación** para Windows, que además vincula el puente: mira la [guía paso a paso](GUIA_PASO_A_PASO.md). Con ADB y a mano, con las
huellas para comprobar las descargas, está en [Instalación](INSTALLATION.md). Cuatro cosas que conviene saber antes:

1. **Instala las dos de la misma versión y del mismo origen.** No mezcles una descargada con una compilada por ti: con firmas distintas, el reloj y el
   teléfono no se comunican.
2. **Google Home no funciona con las APK descargadas.** Google autoriza por paquete, firma y cuentas de prueba, y las de esas APK son las del proyecto
   del autor. Para usarlo tienes que compilar con tu firma y crear tu cliente. El resto de la app no lo necesita.
3. **Si ya tenías una compilación con otra firma, desinstálala antes.** Perderás sus ajustes, la clave de API y la vinculación del puente.
4. **Para vincular el puente a mano hace falta también `puente.ps1`**, que está en Releases y en `tools/`. El asistente no lo necesita.

## 4. Compilar tu propia versión

Hazlo si quieres Google Home, cambiar algo o no depender de una APK ajena. Si no, salta al [apartado 5](#5-vincular-el-puente).

### El SDK de Google Home, primero

**El módulo del teléfono no compila sin él**, aunque no vayas a usar Google Home. Google no lo publica en Maven y no se puede redistribuir aquí:

1. Entra con tu cuenta en la [página del SDK](https://developers.home.google.com/apis/android/sdk), acepta sus condiciones y descárgalo.
2. Descomprímelo en una carpeta. Dentro hay un directorio `com`.
3. En la raíz del proyecto crea `google-home-sdk.properties`, que Git ignora, con la ruta de la carpeta **que contiene** `com`, con barras normales:

   ```properties
   repository=C:/ruta/a/la/carpeta/del/sdk
   ```

   También sirve la propiedad de Gradle `googleHomeSdkRepository`.

El proyecto usa `play-services-home` y `play-services-home-types` **17.1.0**; el autor los tiene en una carpeta llamada `google-home-sdk-1.10.1`. Si tu
descarga trae otra versión, mira el nombre de la carpeta dentro de `com/google/android/gms/play-services-home/` y ponlo en `googleHome`, en
`gradle/libs.versions.toml`. Con otra versión no se ha probado.

### El resto

- **Java.** Hace falta alguno instalado para arrancar Gradle; el de Android Studio sirve. El proyecto se compila con **JDK 21**, que Gradle descarga si no lo encuentra.
- **SDK de Android 37.1** para el teléfono y el reloj, y 36.1 para el módulo común. Indica dónde está con `ANDROID_HOME` o en `local.properties`.
- No hace falta instalar Gradle: el proyecto trae el suyo.

```powershell
.\gradlew.bat :mobile:assembleDebug :wear:assembleDebug
.\gradlew.bat :core:testDebugUnitTest :mobile:testDebugUnitTest :wear:testDebugUnitTest
```

Las APK quedan en `mobile/build/outputs/apk/debug/` y `wear/build/outputs/apk/debug/`.

### La firma

- Las dos APK deben llevar **la misma firma**. Compiladas en la misma computadora, las de depuración ya la comparten.
- Guarda una copia de esa clave. Si la pierdes o compilas en otra computadora, no podrás actualizar encima de lo instalado.
- La variante `release` se firma con tu clave si creas `firma.properties` en la raíz (Git lo ignora). Sin él, sale sin firmar.

## 5. Vincular el puente

Se hace **una vez**. Desde entonces la app activa el puente sola. El [asistente de instalación](GUIA_PASO_A_PASO.md#con-el-asistente-de-instalación) lo hace por ti; aquí está cómo
hacerlo con el script.

### Antes de empezar

1. Las dos APK instaladas, y las apps de Gemini y Claude con tu sesión iniciada en el teléfono.
2. `puente.ps1`, de [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) o de `tools/` en este repositorio.
3. En el teléfono: **depuración USB** encendida, **Wi-Fi** conectada y pantalla **desbloqueada**.
4. Teléfono y computadora conectados con el cable. Acepta la depuración para la computadora si la pide.

### Paso a paso

1. En la carpeta del repositorio, ejecuta esto. Si no bajaste el repositorio, usa el `puente.ps1` de [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) dentro de la carpeta `platform-tools` y escribe `.\puente.ps1` en lugar de
   `tools\puente.ps1`.

   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\puente.ps1 -Vincular
   ```

2. En el teléfono aparece **«¿Permitir depuración USB?»**. Marca **Permitir siempre** y acepta. No es la clave de tu computadora: es la de la app, que se
   acaba de crear dentro del teléfono.
3. Si pregunta por la **red Wi-Fi**, acepta también, y marca **Permitir siempre** solo si la red es tuya.
4. Cuando el script diga **Listo**, quita el cable. **No apagues la depuración USB.**
5. Quita la caducidad de 7 días, como explica el [apartado 6](#6-la-depuración-y-los-7-días).
6. En la app del teléfono, Inicio debe decir **«Todo listo»**. Prueba la esfera de Gemini.

Durante la vinculación, el script abre unos segundos el puerto de red de ADB (5555) y lo vuelve a cerrar.

### Cuándo se activa solo

- **Al reiniciar el teléfono**, cuando lo desbloqueas por primera vez y hay Wi-Fi. Probado: el ayudante arrancó alrededor de un minuto después de encender.
- **Al actualizar la app.**
- **Al llamar desde el reloj**, si estaba apagado. La esfera dice «Activando el puente».
- **A mano:** Inicio › **Puente con el reloj** › **Activar el puente**.

La Wi-Fi solo hace falta para activarlo. Ya activo, funciona sin ella. Reiniciar el reloj no lo apaga; cambiar el modo USB del teléfono, por ejemplo a
«Transferir archivos», **sí**, porque Android reinicia la depuración.

### Todas las órdenes del script

| Orden | Qué hace |
| --- | --- |
| `puente.ps1` | Activa el puente ahora, sin vincular. Dura hasta el próximo reinicio |
| `puente.ps1 -Vincular` | Vincula la app, una vez, para que lo active ella |
| `puente.ps1 -Estado` | Dice si está activo |
| `puente.ps1 -Registro` | Estados, tiempos y volumen de las últimas llamadas. Nunca lo que se dijo |
| `puente.ps1 -Detener` | Cuelga si hay llamada y lo apaga |
| `puente.ps1 -Desvincular` | Quita a la app el permiso de activarlo |
| `-Serial <serie>` | Elige el teléfono si hay varios conectados |

Si no quieres dar a la app un permiso permanente, usa `puente.ps1` a secas cada vez que reinicies.

## 6. La depuración y los 7 días

Es la parte que más confunde. Hay dos depuraciones distintas:

| | Depuración USB | Depuración inalámbrica |
| --- | --- | --- |
| **En el teléfono** | **Debe quedarse encendida.** Si la apagas, el puente se cierra | No tienes que tocarla: la app la enciende unos segundos para activar el puente y la vuelve a apagar |
| **En el reloj** | No hace falta | Solo para instalar o actualizar. Después, apágala |

Si ya tenías encendida la inalámbrica del teléfono, la app la usa y la deja como estaba.

### Que la vinculación no caduque

Android **olvida a los 7 días las autorizaciones de depuración**. Usar el puente a diario no renueva el plazo (medido en Android 17). Si caduca, la app dirá
que el teléfono ya no la reconoce y tendrás que vincularla otra vez, con el asistente o con el script y el cable.

Para evitarlo, en el teléfono:

1. Abre los ajustes de Android › **Opciones de desarrollador**. También hay un botón en la app, en Inicio › Puente con el reloj.
2. En la parte de depuración, busca el ajuste que **inhabilita el tiempo de espera de autorización de ADB** (en inglés, *Disable adb authorization
   timeout*). En un Samsung en español se llama **Desactivar espera autorización adb**; el texto cambia según la marca
   y la versión.
3. **Enciéndelo.** Ojo con el sentido: encendido significa que las autorizaciones **no** caducan.

Para comprobarlo desde la computadora:

```powershell
adb shell settings get global adb_allowed_connection_time
```

`0` es que no caducan.

No confundas ese ajuste con **«Revocar autorizaciones de depuración USB»**, que está cerca y hace lo contrario: borra todas, la de la app incluida.

### Coste de seguridad

- **La app vinculada puede hacer en tu teléfono lo mismo que una computadora autorizada por ADB:** instalar apps, cambiar ajustes, ver la pantalla. El
  código solo usa ese acceso para el puente, pero el permiso es así de amplio. No instales una copia en la que no confíes.
- Con la depuración USB encendida, alguien con tu teléfono **desbloqueado** y un cable podría autorizar su computadora.
- Quitar la caducidad vale para **todas** las autorizaciones, no solo para la de esta app. Revoca las que no uses.
- La clave de la app se crea en el teléfono, se guarda cifrada con el almacén de Android y no sale de él.
- Algunas apps, sobre todo de bancos, pueden negarse a abrir con la depuración encendida. Depende de cada una; no se ha hecho una lista.

## 7. Las tres esferas

Desliza para cambiar: **Gemini** a la izquierda, **Privado** en el centro y **Duet** a la derecha.

| Gesto | Qué hace |
| --- | --- |
| Quedarte en Gemini o Duet (0,7 s) | Empieza la llamada. Pasar de largo no llama |
| Tocar la esfera en una llamada | Pausa o reanuda el micrófono. Si está respondiendo, la interrumpe |
| Tocar la esfera de Privado | Empieza a escuchar |
| Girar la corona en una llamada | Cambia el volumen |
| **Colgar**, abajo | Termina la llamada |
| **✕**, Atrás o deslizar desde el borde izquierdo | Cuelga si hay llamada y cierra la app |
| Cambiar de esfera | Cuelga la llamada en curso |
| Que se apague la pantalla del reloj | Cuelga la llamada. Después hace falta un toque para volver a llamar |

El reloj vibra al conectar, al terminar y, de otra forma, al fallar. Los hilos del dibujo se mueven con la voz; quietos significa pausa o error.

**Accesos directos:** el mosaico **Gemini, Privado y Duet** abre cada esfera, y con Gemini y Duet empieza la llamada. Hay otro mosaico solo para Privado, y
una complicación para la esfera del reloj.

## 8. Gemini y Duet

### Qué pasa al llamar

1. El reloj avisa al teléfono, que abre la app oficial y empieza su conversación de voz.
2. El ayudante cambia su micrófono por el del reloj y manda su voz al altavoz del reloj.
3. Cuando ves **«Te escucho»**, habla.

Mientras suena la respuesta, el reloj manda silencio para que el asistente no se oiga a sí mismo. Por eso, para interrumpirlo hay que **tocar**, no hablar
encima.

### Lo que debes saber

- **Gemini se abre en «Tareas»**, el modo que puede actuar en el teléfono. Esas acciones las decide Gemini y no pasan por esta app.
- **Si Gemini tenía una conversación abierta, la retoma** en lugar de empezar otra.
- **Con auriculares Bluetooth en el teléfono**, hablas por el reloj y la respuesta sale por los auriculares. Es a propósito.
- **La pantalla del teléfono se queda encendida, tenue,** mientras dura la llamada, para que no se bloquee y la corte.
- **Si hay una llamada telefónica en curso**, no se toca nada: «Hay otra llamada en el teléfono».
- **Si se corta la conexión**, dice «Recuperando la conexión · La llamada sigue» y reenvía hasta 6 segundos de voz. Si el reloj no vuelve, el teléfono
  cuelga a los 20 segundos.

### Con el teléfono bloqueado

No se puede **empezar**: ni Gemini ni Duet lo permiten, y esta app no se salta el bloqueo. El teléfono enciende la pantalla, el reloj dice «Desbloquea el
teléfono» y espera 30 segundos.

**Seguir** hablando si el teléfono se bloquea a mitad está previsto por las dos apps, pero aquí **no se ha comprobado**. En Gemini depende de Configuración ›
«Gemini en la pantalla de bloqueo»; en Duet, de que su aviso «Voice mode» se vea en la pantalla de bloqueo.

### Seguir usando el teléfono durante la llamada

En el teléfono, Inicio › **«Durante una llamada, la app se queda»**. En los ajustes del reloj, «Gemini y Duet en el teléfono».

| Opción | Qué pasa | Estado |
| --- | --- | --- |
| **A la vista** | La llamada ocupa la pantalla del teléfono | De fábrica |
| **Al fondo** | La app se abre unos segundos y vuelve lo que tenías | Experimental |
| **Oculta** | La app no llega a verse. El teléfono debe estar desbloqueado | Experimental |

Para las dos últimas, deja encendidos los avisos de las apps: en Google, la categoría **«Live en Gemini»**; en Claude, **«Voice mode»**. Sin ellos, cortan la
conversación al salir de su pantalla. El indicador del micrófono y el aviso de llamada siguen viéndose en el teléfono.

## 9. Privado

### Conseguir la clave de API

1. Entra en [Google AI Studio › API keys](https://aistudio.google.com/apikey) con tu cuenta y crea una clave.
2. Si te ofrece restringirla, elige **solo la API de Gemini**. Según la [documentación de Google](https://aistudio.google.com/docs/api-key), las claves
   nuevas ya vienen así y las estándar sin restringir se rechazan.
3. En el teléfono: **Privado › Clave de API**, pégala en «Pegar una clave nueva» y toca **Guardar en ambos**, con el reloj cerca. Se queda cifrada en cada
   equipo.
4. Espera un momento antes de probar: una clave recién creada puede tardar cerca de un minuto en funcionar.

Sin el teléfono, se puede escribir desde el reloj: ajustes › Clave y registros › **Guardar una clave**.

La cuota, los precios y los países disponibles son los de tu cuenta de Google. **No pongas nunca la clave en el código, en un Issue o en un diagnóstico.**

### Cómo te escucha

| Modo | Cómo es |
| --- | --- |
| **Gboard** (de fábrica) | El más rápido. Dictas con el teclado de Google y confirmas con ✓. A Gemini va texto, no audio |
| **Manos libres** | Graba y envía al notar silencio. Más cómodo y más lento: manda el audio, con un máximo de 12 segundos |
| **Transcribe Live** | Escribe mientras hablas. Experimental |
| **Elegir automáticamente** | Usa Live con buena red y Gboard de respaldo |

En manos libres puede hacer falta más de un intento para que detecte la voz. Es un fallo conocido, sin causa encontrada. Si te pasa, usa Gboard.

### Quién consulta a Gemini

**El reloj** (de fábrica) suele ser más rápido y no depende del teléfono. **El teléfono** ahorra trabajo al reloj y usa la clave guardada en él. Las órdenes
que se resuelven en el propio reloj no cambian.

### Modelo

En **Privado › Modelo**:

- **Automático** usa `gemini-3.5-flash-lite` y, si falla por cuota, saturación o porque no existe (errores 404, 429, 500 y 503), `gemini-3.1-flash-lite`.
- **Elegir uno** usa solo ese, aunque falle. Los modelos Flash 3.6, 3.7 y 3.8 nunca se usan solos.
- **Descubrir modelos de Google** pide la lista con la clave del teléfono. Que un modelo aparezca no garantiza cuota ni que admita las acciones de la app.

### Cómo te responde

«Leer las respuestas» (encendido de fábrica), voz, velocidad de 0,5 a 2 y volumen de hasta 400 %. Por encima de 100 % puede distorsionar. «Probar en el reloj»
deja oírla y «Reloj al máximo» sube el volumen general. Las voces son las que tenga instaladas el reloj.

### Consumo

Enseña una estimación del mes para Live y 3.5 Flash-Lite, con precios escritos en el código que pueden quedarse viejos. No descuenta créditos ni limita nada:
el gasto real y el presupuesto están en Google AI Studio.

### Conversación e historial

- Recuerda hasta 20 entradas. Al volver tras 30 minutos sin usarla, empieza de cero.
- Se borra con la papelera o diciendo «borra la conversación».
- «Ciérrate» cierra la app.

### Registro de conversaciones

> **Viene encendido de fábrica.** El reloj guarda el texto de lo que dices y de lo que contesta Privado, hasta 48 KB y sin audio, para poder averiguar fallos.

Se apaga en los ajustes del reloj: **Registrar conversaciones**. Apagarlo no borra lo ya guardado; para eso está **Borrar registros**. Ese texto solo sale del
reloj si exportas el diagnóstico.

## 10. Lo que le puedes pedir a Privado

Las frases sencillas se resuelven en el reloj, sin preguntar al modelo. El resto pasa por Gemini, que puede usar las mismas herramientas.

- «Pon un temporizador de quince minutos» · «Pon una alarma a las siete y media» · «Muestra mis alarmas»
- «¿Qué hora es?» · «¿Cuánta batería tengo?»
- «Abre WhatsApp en mi teléfono» · «Abre los ajustes de Bluetooth»
- «Llama a Ana en mi teléfono» · «Envía un mensaje a Ana que diga ya voy»
- «Pausa» · «Siguiente canción» · «Pon el volumen al 40 por ciento en mi teléfono»
- «Llévame a la Plaza de Armas» · «Busca cafeterías en Maps»

La lista completa, con dónde actúa cada una, está en la [guía de uso](USER_GUIDE.md).

**Reglas útiles:**

- Añade **«en mi teléfono»** o **«en mi reloj»** para elegir dónde.
- Llamadas, mensajes y eventos se dejan **preparados**: los confirmas tú.
- No modifica ni borra alarmas ya creadas. Solo puede enseñarlas.
- **No da el clima** ni busca en internet: contesta con lo que sabe el modelo, y puede equivocarse.

## 11. Google Home

> No funciona con las APK descargadas. Necesitas [compilar la app](#4-compilar-tu-propia-versión) y crear tu propio cliente de Google Cloud.

Los pasos, uno a uno: **[Configurar Google Home](GOOGLE_HOME_SETUP.md)**. En resumen: compilas con tu firma, registras su SHA-1 en un proyecto tuyo, te añades
como usuario de prueba y conectas desde **Casa › Ver dispositivos › Conectar Google Home**.

- «Enciende la luz» · «Apaga la tele» · «Prende el enchufe»
- «Pon la luz en azul» · «Pon la luz en blanco cálido» · «Pon la luz al 30 por ciento»

Solo controla **luces, enchufes y televisores**. Probado: encender, apagar, brillo, colores y blancos de una luz, y encender y apagar una TV. El volumen de esa
TV no se pudo usar porque Google no lo ofrece a la app.

## 12. Poweramp y aplicaciones

**Poweramp** es un reproductor de música para el teléfono. Con él puedes decir «Reproduce la playlist Favoritas» o «Muestra mis playlists». Suenan siempre en el
teléfono. En **Casa › Ver playlists** están los nombres; si falta una, actualiza la biblioteca en Poweramp. La lista se consulta en el teléfono con cada orden y
no se envía a Gemini.

**Aplicaciones:** «Abre YouTube Music en mi teléfono». Si dos se llaman igual, elige cuál en **Casa › Ver aplicaciones**.

## 13. La app del teléfono

| Apartado | Qué tiene |
| --- | --- |
| **Inicio** | Si todo está listo o qué falta, el puente, cómo se queda la app en una llamada, los asistentes y los permisos |
| **Privado** | Cómo te escucha y te responde, quién consulta, modelo, clave y consumo |
| **Casa** | Google Home, playlists y aplicaciones |
| **Registro** | Exportar el diagnóstico y borrar el registro del teléfono |

- Los cambios **se guardan al tocarlos**. Si el reloj no está cerca, se aplican cuando vuelve.
- La clave de API es la excepción: tiene su botón y necesita el reloj cerca.
- No hace falta dejarla abierta. Mientras el puente está activo ocupa unos 50 MB de memoria, y en reposo espera sin consultar nada.

## 14. Permisos

| Permiso | Dónde | Para qué |
| --- | --- | --- |
| Micrófono | Reloj | Hablar con Gemini y Duet, y con Privado en manos libres y Live |
| Micrófono | Teléfono | Transcribir en el teléfono lo que dices al reloj. Opcional |
| Contactos | Los dos | Llamar o escribir por nombre. Sin él, usa números. Opcional |
| Alarmas | Reloj | Crear alarmas y temporizadores en la app del reloj |
| Internet y red | Los dos | Gemini, y buscar la Wi-Fi cuando falla el Bluetooth |
| Ajustes de audio y servicio en primer plano | Teléfono | Controlar el volumen y mantener el enlace de voz durante una llamada |
| Aviso de arranque | Teléfono | Activar el puente al reiniciar |
| `WRITE_SECURE_SETTINGS` | Teléfono | Encender y apagar la depuración inalámbrica. **Solo se concede por ADB**, al vincular |
| Vibración | Reloj | Avisar al conectar, terminar o fallar |

## 15. Privacidad y seguridad

- **No hay servidor de este proyecto, publicidad ni analítica.**
- **Gemini y Duet:** tu voz va cifrada del reloj al teléfono y ahí la recibe la app oficial, con sus condiciones y tu cuenta. Esta app no la guarda.
- **Privado:** el texto, el contexto reciente y, en manos libres o Live, el audio van a la API de Gemini. Con Gboard, el dictado lo procesa el teclado.
- **Contactos, apps y playlists** se consultan en el equipo; no se envía la lista entera.
- El **registro de conversaciones** está encendido de fábrica: [cómo apagarlo](#registro-de-conversaciones).
- Lee también [lo que implica vincular el puente](#coste-de-seguridad).

Dos riesgos aceptados: otra app instalada en el **reloj** podría abrir una esfera y empezar una llamada, aunque se vería y no recibiría el audio; y otra
instalada en el **teléfono** podría estorbar la conexión del puente, sin poder oír ni hablar.

El detalle está en la [política de privacidad](PRIVACY_POLICY.md) y en [cómo funciona el puente](PUENTE_ESFERAS.md).

## 16. Si algo falla

Los mensajes de la app y qué hacer con cada uno están en [Solución de problemas](TROUBLESHOOTING.md). Lo primero que conviene mirar:

1. La app del teléfono, en **Inicio**: dice qué falta.
2. Que la **depuración USB** siga encendida y haya **Wi-Fi**.
3. Que las dos apps tengan la **misma versión**.
4. `tools\puente.ps1 -Estado` y `-Registro`, con el cable puesto. [Dónde conseguirlo](#paso-a-paso).

## 17. Quitarlo todo

En este orden, con el teléfono conectado por cable y `puente.ps1` ([dónde conseguirlo](#paso-a-paso)):

1. Apaga el puente y quita la vinculación:

   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\puente.ps1 -Detener
   powershell -ExecutionPolicy Bypass -File tools\puente.ps1 -Desvincular
   ```

2. Si conectaste Google Home, retira su acceso desde tu cuenta de Google.
3. Desinstala en los dos. Se borran ajustes, clave e historial:

   ```powershell
   adb -s ID_DEL_RELOJ uninstall com.oficial.gemini
   adb -s ID_DEL_TELEFONO uninstall com.oficial.gemini
   ```

4. En las opciones de desarrollador del teléfono, toca **Revocar autorizaciones de depuración USB**. Quita también las de tus computadoras.
5. En ese mismo sitio, vuelve a dejar que las autorizaciones caduquen y apaga la **depuración USB**. Apaga la inalámbrica del reloj si sigue encendida.
6. Borra la clave en [Google AI Studio](https://aistudio.google.com/apikey) si no la usas para otra cosa. Desinstalar no la anula.

## 18. Para agentes y para quien quiera adaptarla

Empieza por **[AGENTS.md](../AGENTS.md)**: cómo atender un encargo de adaptación, estructura, compilación, qué no cambiar sin medir y dónde están los textos que
dependen del idioma o del equipo. Si vas a pedírselo a un agente, el [mensaje listo para copiar](../README.md#recomendación-personal) está en el README.

Lo más probable que haya que tocar en otro teléfono:

1. Los textos que el puente busca en Gemini, si tu idioma no es español ni inglés.
2. El botón de colgar de cada app, si cambió con una actualización.
3. Los tiempos de espera, si tu teléfono abre las apps más despacio.
4. Lo específico de Samsung, si el tuyo es de otra marca.

Si consigues que funcione en otros equipos, cuéntalo en un Issue: ahora mismo la lista de probados tiene un teléfono y un reloj.
