# Guía paso a paso, sin saber de computadoras

Hay tres maneras de instalar Multi Asistente. Elige una:

| | Para quién | Qué haces tú |
| --- | --- | --- |
| **1. Con tu agente de inteligencia artificial** | Si ya usas Claude, Codex, Gemini en Antigravity u otro que pueda usar tu computadora. **Es la que recomiendo** | Pegarle [un mensaje](../README.md#con-un-agente) y aceptar los avisos |
| **2. [Con el asistente de instalación](#con-el-asistente-de-instalación)** | Para todos los demás, con una computadora con Windows 10 u 11 | Abrir un archivo y seguir los pasos |
| **3. [A mano](#a-mano)** | Si el asistente no se abre o algo falla en él | Copiar unas pocas órdenes |

Calcula unos quince minutos con el asistente y media hora a mano.

## Antes de empezar

- [ ] Tu **teléfono** tiene Android 14 o posterior. Con Android 11, 12 o 13 solo podrás usar Privado. Se ve en Ajustes › Acerca del teléfono.
- [ ] Tu **reloj** usa Wear OS 3 o posterior y ya está emparejado con el teléfono.
- [ ] Los dos tienen batería. Mejor el reloj en su cargador: así no se duerme a la mitad.
- [ ] Teléfono, reloj y computadora están en **la misma red Wi-Fi**, sin VPN. Las de hoteles, escuelas y oficinas suelen impedir que los equipos se vean.
- [ ] En el teléfono están las apps de **Gemini** y **Claude**, con tu sesión iniciada. Con una basta. Para usar solo Privado no hacen falta.

Solo se ha probado en un [Galaxy S25 Ultra y un TicWatch Pro 5](SUPPORTED_DEVICES.md). En otros equipos, los nombres de los menús pueden cambiar.

## Con el asistente de instalación

Se probó en emuladores y por partes; **de principio a fin, con equipos reales, todavía no**. Si se atasca, tienes [el camino a mano](#a-mano).

1. Entra en [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) y baja hasta **Assets**, la lista de archivos. Toca
   **`Instalar-MultiAsistente-2.5.0.exe`** para descargarlo; «Source code» no te sirve. No necesitas nada más: lleva
   dentro las dos apps y ADB, la herramienta de Google para hablar con equipos Android.
2. Ábrelo. Windows puede avisar, porque el archivo **no está firmado**: esa firma se paga cada año y este es un proyecto personal.
   - Si el navegador dice que no se descarga habitualmente, elige **Conservar**.
   - Si sale «Windows protegió su PC», toca **Más información** y luego **Ejecutar de todas formas**.
   - Si prefieres asegurarte antes, [comprueba su huella](INSTALLATION.md#comprobar-la-descarga).
   - Si Windows no te da esa opción, tienes activado el Control inteligente de aplicaciones. No lo apagues por esto: usa [el camino a mano](#a-mano).
3. Si Windows pregunta si **adb.exe** puede usar la red, permítelo en **redes privadas**. Sin eso no encontrará tus equipos.
4. Sigue los pasos de la ventana. En cada uno te dice qué tocar, espera a que lo hagas y avisa cuando está bien:

| Paso | Qué pasa |
| --- | --- |
| Tu teléfono | Enciendes dos ajustes, escribes un código de seis números y se instala la app |
| Tu reloj | Lo mismo en el reloj |
| Permiso de micrófono | Lo aceptas en el reloj |
| Clave para Privado | La creas en la página de Google y la pegas **en el teléfono**, no en la computadora. Opcional |
| Puente con Gemini y Duet | Aceptas uno o dos avisos en el teléfono |
| Que no caduque | Enciendes un ajuste para no repetir lo anterior cada semana |
| Google Home | Te explica lo que hace falta. Opcional y para usuarios avanzados |
| Listo | Comprueba cómo quedó todo |

No pide permisos de administrador. Al cerrarlo borra lo que sacó, y puedes abrirlo otra vez para terminar algo que dejaste
para después. Enciende de nuevo la Depuración inalámbrica en los dos equipos y repasa los pasos: volver a instalar no borra nada.

**Si algo falla:** el recuadro de abajo dice qué pasó y qué hacer. En el paso del teléfono hay un botón para hacerlo **con cable**. Si el
reloj no se deja vincular, toca **Lo haré después**, sigue con lo demás e instala el reloj [a mano](#a3-el-reloj).

## A mano

Hace lo mismo que el asistente. Las órdenes se copian tal cual; solo cambias lo que está en MAYÚSCULAS.

### A1. Preparar la carpeta

1. Descarga [Platform Tools para Windows](https://developer.android.com/tools/releases/platform-tools), de Google. Haz clic derecho en el ZIP y elige **Extraer todo**.
2. Descarga de [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) estos tres archivos y mételos en la carpeta **`platform-tools`**, la que tiene
   `adb.exe` (puede verse solo como `adb`): `MultiAsistente-telefono-2.5.0.apk`, `MultiAsistente-reloj-2.5.0.apk` y `puente.ps1`.
3. Con esa carpeta abierta en el Explorador, haz clic en la barra de direcciones de arriba, escribe `powershell` y pulsa Intro. Se abre una ventana azul o negra.
4. Copia esto, pégalo con clic derecho y pulsa Intro:

   ```powershell
   .\adb version
   ```

   Debe contestar `Android Debug Bridge version…`. Si dice que no reconoce el nombre, no estás en la carpeta correcta: repite el punto 3.

### A2. El teléfono

1. **Ajustes › Acerca del teléfono** (en un Samsung, también **Información de software**). Toca **siete veces** «Número de compilación» hasta que diga que ya eres
   desarrollador.
2. Vuelve a Ajustes. Al final, o dentro de Sistema, aparece **Opciones de desarrollador**. Enciende **Depuración por USB**. Si un Samsung no te deja, apaga antes
   Seguridad y privacidad › **Bloqueador automático**.
3. Si usaste antes el asistente, apaga la **Depuración inalámbrica** del teléfono: si no, saldrá dos veces y las órdenes fallarán.
4. Conecta el cable a la computadora, con el teléfono desbloqueado, y escribe esto:

   ```powershell
   .\adb devices
   ```

   En el teléfono sale «¿Permitir depuración por USB?»: marca **Permitir siempre** y acepta. Repite la orden y mira lo que contesta:

   | Lo que sale | Qué significa |
   | --- | --- |
   | Unas letras y números, y `device` | Bien |
   | `unauthorized` | Falta aceptar el aviso del teléfono. Si no lo ves, quita el cable y vuelve a ponerlo |
   | Nada debajo de `List of devices` | El cable solo carga, falla el puerto, o falta el [controlador de Samsung](https://developer.samsung.com/android-usb-driver) o de tu marca |

5. Instala la app. Debe terminar en `Success`:

   ```powershell
   .\adb -d install -r .\MultiAsistente-telefono-2.5.0.apk
   ```

### A3. El reloj

1. En el reloj: **Ajustes › Sistema › Acerca de › Versiones** y toca **siete veces** «Número de compilación». El camino cambia un poco según el reloj.
2. Conecta el reloj a la **misma Wi-Fi** que la computadora. Muchos la apagan solos cuando usan Bluetooth: déjalo en el cargador y mira en Ajustes › Conectividad que esté conectada.
   Después, en **Ajustes › Opciones de desarrollador**, enciende **Depuración ADB** y **Depuración inalámbrica**.
3. Dentro de Depuración inalámbrica, toca **Vincular dispositivo nuevo**. Salen un código de seis números y una dirección, como `192.168.1.20:41234`. Escríbelos aquí:

   ```powershell
   .\adb pair DIRECCION CODIGO
   ```

   Debe decir `Successfully paired`.
4. Vuelve atrás una pantalla en el reloj. Ahí sale **otra** dirección, que termina en un número distinto. Usa esa:

   ```powershell
   .\adb connect OTRA_DIRECCION
   ```

   ```powershell
   .\adb -s OTRA_DIRECCION install -r .\MultiAsistente-reloj-2.5.0.apk
   ```

   Puede tardar un par de minutos. Debe terminar en `Success`.
5. Apaga la **Depuración inalámbrica** del reloj.

### A4. Permisos y clave

1. Abre **Multi Asistente** en el reloj. Si sale el dictado, ciérralo. Desliza hasta **Gemini**, tócalo y acepta el micrófono: **Con la app en uso**. Después dirá que falta
   activar el puente: es normal. Contactos lo pedirá más adelante, la primera vez que llames o escribas a alguien.
2. Para Privado, crea una clave en [Google AI Studio](https://aistudio.google.com/apikey) desde el teléfono. Cópiala, abre Multi Asistente en el teléfono, entra en
   **Privado › Clave de API**, pégala y toca **Guardar en ambos**. Es como una contraseña: no se la mandes a nadie.

### A5. El puente con Gemini y Duet

Antes, lee [qué permiso le das](MANUAL.md#coste-de-seguridad): la app podrá hacer en tu teléfono lo mismo que una computadora autorizada.

1. Con el teléfono conectado por cable, desbloqueado y con Wi-Fi:

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\puente.ps1 -Vincular
   ```

2. Mira el teléfono. Marca **Permitir siempre** en el aviso de depuración y acepta. Si pregunta por la red Wi-Fi, haz lo mismo si es la tuya; si no lo es, acepta sin marcarlo.
3. Cuando diga **Listo**, quita el cable. **Deja encendida la Depuración por USB**: sin ella el puente se apaga.
4. En Opciones de desarrollador, enciende **Desactivar espera autorización adb** (también puede llamarse «Inhabilitar tiempo de espera de autorización de ADB»). Encendido
   significa que la vinculación **no** caduca a los 7 días. No toques «Revocar autorizaciones de depuración», que está cerca y las borra todas.

## Comprobar que quedó bien

- [ ] En la app del teléfono, **Inicio** dice «Todo listo». Si solo usas Privado, dirá que falta el puente o un asistente: es normal.
- [ ] En el reloj, con el teléfono desbloqueado, deslizas a **Gemini** o a **Duet**, lees «Te escucho» y te contesta por el reloj.
- [ ] Privado entiende «Pon un temporizador de cinco minutos».
- [ ] La Depuración inalámbrica quedó apagada en los dos. La Depuración por USB del teléfono, **encendida si usas el puente** y apagada si solo usas Privado.

Para tenerla a mano, añade en el reloj el mosaico **Gemini, Privado y Duet**: mantén pulsado cualquier mosaico y toca **+**.

¿Algo no cuadra? Mira la [solución de problemas](TROUBLESHOOTING.md) o abre una Issue contando qué paso era, qué decía la pantalla y el modelo de tus equipos. No
pongas tu clave ni el código de vinculación.

## Palabras que quizá no conozcas

- **APK:** el archivo con el que se instala una app de Android fuera de Google Play.
- **ADB:** la herramienta oficial de Google para que una computadora hable con un equipo Android. Solo funciona si tú lo autorizas en ese equipo.
- **Opciones de desarrollador:** un menú de Android que viene escondido. Encenderlo no estropea nada ni borra datos.
- **Puente:** la parte de esta app que lleva tu voz del reloj a Gemini o Duet en el teléfono, y su respuesta de vuelta.
- **Clave de API:** una contraseña larga con la que Privado usa Gemini en tu nombre.
