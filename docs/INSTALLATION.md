# Instalación y actualización

Hay dos caminos: **descargar las APK** (lo normal) o **compilar tu propia versión** (obligatorio para Google Home). Después, para hablar con Gemini y
Duet, hay que [vincular el puente](MANUAL.md#5-vincular-el-puente).

## Qué vas a necesitar

- **ADB**, que viene en [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools).
- Teléfono y reloj con Android 11 (API 30) o posterior, ya emparejados con la app del fabricante del reloj.
- En los dos, las **opciones de desarrollador**: en la información del dispositivo, toca siete veces el número de compilación.

## 1. Descargar

De [Releases](https://github.com/LalitoDesarrollador/GeminiAssistant/releases), los tres archivos de la misma versión:

| Archivo | Va en |
| --- | --- |
| `GeminiAssistant-telefono-2.4.0.apk` | El teléfono |
| `GeminiAssistant-reloj-2.4.0.apk` | El reloj |
| `SHA256SUMS.txt` | Tu computadora, para comprobar los otros dos |

Comprueba en PowerShell que llegaron bien:

```powershell
Get-FileHash .\GeminiAssistant-*-2.4.0.apk -Algorithm SHA256
```

Deben coincidir con `SHA256SUMS.txt` y con estos valores de la 2.4.0:

```text
f95f6b55e04b6e32394b50be75290df0f6c27e6be7ec94500a4e61653955c2d8  GeminiAssistant-telefono-2.4.0.apk
714ae4f8ec31b9bc830ef3aa9f697d1f1c99a7f0bcd4c2908d2179c0c81c7726  GeminiAssistant-reloj-2.4.0.apk
```

### Lo que conviene saber de esas APK

- **Van en pareja.** Teléfono y reloj deben llevar la misma versión y el mismo origen. Con firmas distintas, Android no deja que se comuniquen.
- **Están firmadas con una clave de desarrollo**, no con una firma de tienda. No están en Google Play, así que Play Protect puede avisar al instalarlas.
- **Google Home no funciona con ellas.** Google lo autoriza por paquete, firma y cuentas de prueba del proyecto de quien compiló. Para usarlo,
  [compila la app](MANUAL.md#4-compilar-tu-propia-versión) y [crea tu propio cliente](GOOGLE_HOME_SETUP.md). Todo lo demás no lo necesita.
- **Si ya tienes una compilación con otra firma**, hay que desinstalarla antes. Se pierden sus ajustes, su clave de API y su vinculación.
- Para vincular el puente hace falta además `tools/puente.ps1`, que **no** viene en la descarga: bájalo de este repositorio.

## 2. Instalar en el teléfono

Con la **depuración USB** encendida y el cable conectado, acepta el aviso del teléfono y ejecuta:

```powershell
adb devices -l
adb -s ID_DEL_TELEFONO install -r .\GeminiAssistant-telefono-2.4.0.apk
```

También puedes abrir la APK en el propio teléfono, pero necesitarás ADB de todos modos para el reloj y el puente.

## 3. Instalar en el reloj

El reloj se instala por Wi-Fi, en la misma red que la computadora:

1. En el reloj, en las opciones de desarrollador, enciende **Depuración inalámbrica**.
2. Dentro, elige vincular un dispositivo nuevo. Verás un código y una dirección con su puerto.
3. En la computadora:

   ```powershell
   adb pair IP_DEL_RELOJ:PUERTO_DE_VINCULACION
   adb connect IP_DEL_RELOJ:PUERTO_DE_CONEXION
   adb devices -l
   adb -s ID_DEL_RELOJ install -r .\GeminiAssistant-reloj-2.4.0.apk
   ```

   Son **dos puertos distintos**: el de vincular sale junto al código; el de conectar, en la pantalla principal de Depuración inalámbrica.
4. **Al terminar, apágala.** En el reloj solo hace falta para instalar, y encendida gasta batería.

## 4. Primera configuración

1. Abre la app en el reloj y concede **Micrófono**.
2. Abre la app del teléfono. **Inicio** dice si está todo listo o qué falta.
3. Para Gemini y Duet: [vincula el puente](MANUAL.md#5-vincular-el-puente).
4. Para Privado: **Privado › Clave de API**, pega tu clave y toca **Guardar en ambos**, con el reloj cerca.
5. Añade en el reloj el mosaico **Gemini, Privado y Duet** si quieres abrir cada esfera con un toque.

## Actualizar

Instala las dos APK nuevas con `adb install -r`, igual que la primera vez. Se conservan los ajustes, la clave y la vinculación, siempre que la firma sea
la misma.

`INSTALL_FAILED_UPDATE_INCOMPATIBLE` significa que la app instalada tiene otra firma: por ejemplo, pasas de una compilación tuya a la descargada. No hay
forma de conservar los datos; hay que desinstalar, instalar las dos de nuevo y volver a configurar.

## Desinstalar

Está en el manual, con el orden correcto: [Quitarlo todo](MANUAL.md#17-quitarlo-todo).
