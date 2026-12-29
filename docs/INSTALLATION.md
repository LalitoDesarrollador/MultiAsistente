# Instalación y actualización

Esta es la versión corta, para quien ya conoce ADB. Si no es tu caso, sigue la **[guía paso a paso](GUIA_PASO_A_PASO.md)**: con el asistente de instalación no tienes
que escribir ninguna orden.

Hay dos caminos: **descargar las APK** (lo normal) o **compilar tu propia versión** (obligatorio para Google Home). Después, para hablar con Gemini y
Duet, hay que [vincular el puente](MANUAL.md#5-vincular-el-puente).

## Qué vas a necesitar

- **ADB**, que viene en [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools). El asistente ya lo trae.
- Teléfono y reloj con Android 11 (API 30) o posterior, ya emparejados con la app del fabricante del reloj.
- En los dos, las **opciones de desarrollador**: en la información del dispositivo, toca siete veces el número de compilación.

## 1. Descargar

De [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases), los archivos de la misma versión:

| Archivo | Va en |
| --- | --- |
| `Instalar-MultiAsistente-2.5.0.exe` | Tu computadora con Windows. Lleva dentro todo lo demás: si lo usas, no descargues nada más |
| `MultiAsistente-telefono-2.5.0.apk` | El teléfono |
| `MultiAsistente-reloj-2.5.0.apk` | El reloj |
| `puente.ps1` | Tu computadora, para vincular el puente a mano |
| `SHA256SUMS.txt` | Tu computadora, para comprobar los demás |

### Comprobar la descarga

Descarga también `SHA256SUMS.txt` en la misma carpeta. Abre esa carpeta en el Explorador, escribe `powershell` en la barra de direcciones de arriba, pulsa Intro y pega esto. Para el asistente:

```powershell
Get-FileHash .\Instalar-MultiAsistente-2.5.0.exe
```

Para las dos APK:

```powershell
Get-FileHash .\MultiAsistente-*.apk
```

La columna `Hash` debe coincidir con la línea de ese archivo en `SHA256SUMS.txt`, que se abre con el Bloc de notas. Da igual que esté en mayúsculas. Las dos APK de la 2.5.0, además, con estos valores:

```text
1d9f17dbdd9d4c599904edb6630a3c1fd3e45c8ce1ab0317aea18dc6f052c9fb  MultiAsistente-telefono-2.5.0.apk
8ac48b7296b0f213c77f3612e90aa434f61ea92b6f67efb338f2edc3ed8c09d9  MultiAsistente-reloj-2.5.0.apk
```

### Lo que conviene saber de esas APK

- **Van en pareja.** Teléfono y reloj deben llevar la misma versión y el mismo origen. Con firmas distintas, Android no deja que se comuniquen.
- **Desde la 2.5.0 llevan la firma definitiva del proyecto**, que se mantendrá en las siguientes: se instalan una encima de otra. Su certificado:
  `SHA-256 4D:57:9E:40:42:33:65:67:C7:C6:6D:AC:65:37:A7:0E:7B:37:B7:4C:D5:F0:97:6B:B3:F4:06:5E:AA:AB:94:2E`. No están en Google Play, así que Play Protect puede avisar al instalarlas.
- **Google Home no funciona con ellas.** Google lo autoriza por paquete, firma y cuentas de prueba del proyecto de quien compiló. Para usarlo,
  [compila la app](MANUAL.md#4-compilar-tu-propia-versión) y [crea tu propio cliente](GOOGLE_HOME_SETUP.md). Todo lo demás no lo necesita.
- **Si vienes de la 2.4.0** (se llamaba Gemini Assistant) **o de una compilación con otra firma**, hay que desinstalarla antes. Se pierden sus ajustes, su clave de API y su vinculación.
- Para vincular el puente a mano hace falta además `puente.ps1`: está en Releases y en `tools/`. Encuentra ADB si lo dejas en la carpeta de `adb.exe`.

## 2. Instalar en el teléfono

Con la **depuración USB** encendida y el cable conectado, acepta el aviso del teléfono y ejecuta:

```powershell
adb devices -l
adb -s ID_DEL_TELEFONO install -r .\MultiAsistente-telefono-2.5.0.apk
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
   adb -s ID_DEL_RELOJ install -r .\MultiAsistente-reloj-2.5.0.apk
   ```

   Son **dos puertos distintos**: el de vincular sale junto al código; el de conectar, en la pantalla principal de Depuración inalámbrica.
4. **Al terminar, apágala.** En el reloj solo hace falta para instalar, y encendida gasta batería.

## 4. Primera configuración

1. Abre la app en el reloj y concede **Micrófono**. Sale en español si el equipo está en español y, si no, en inglés; [se puede cambiar](MANUAL.md#idioma).
2. Abre la app del teléfono. **Inicio** dice si está todo listo o qué falta.
3. Para Gemini y Duet: [vincula el puente](MANUAL.md#5-vincular-el-puente).
4. Para Privado: **Privado › Clave de API**, pega tu clave y toca **Guardar en ambos**, con el reloj cerca.
5. Añade en el reloj el mosaico **Gemini, Privado y Duet** si quieres abrir cada esfera con un toque.

## Actualizar

Abre el asistente de la versión nueva, o instala las dos APK con `adb install -r`, igual que la primera vez. Se conservan los ajustes, la clave y la vinculación, siempre que la firma sea
la misma.

`INSTALL_FAILED_UPDATE_INCOMPATIBLE` significa que la app instalada tiene otra firma: por ejemplo, vienes de la 2.4.0 o de una compilación tuya. No hay
forma de conservar los datos; hay que desinstalar, instalar las dos de nuevo y volver a configurar.

## Desinstalar

Está en el manual, con el orden correcto: [Quitarlo todo](MANUAL.md#17-quitarlo-todo).
