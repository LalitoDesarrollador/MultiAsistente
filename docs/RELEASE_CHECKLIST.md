# Lista para publicar una versión

## Decisiones pendientes para una distribución amplia o en tienda

- [x] Elegir licencia y añadir `LICENSE` (Apache 2.0, desde la 2.5.0).
- [x] Nombre e icono propios (Multi Asistente, desde la 2.5.0).
- [ ] Definir el contacto del responsable.
- [ ] Completar fecha y contacto en `docs/PRIVACY_POLICY.md`.
- [ ] Publicar la política de privacidad en una URL estable y enlazarla desde la app.
- [ ] Revisar elegibilidad, edad y regiones según las condiciones vigentes de Gemini API.
- [x] Clave de firma permanente, fuera del repositorio y respaldada (desde la 2.5.0). Perderla obligaría a todos a desinstalar.

## Código y calidad

- [ ] El árbol Git está limpio y no contiene secretos.
- [ ] `versionCode` aumentó en `wear` y `mobile`.
- [ ] `versionName` coincide en ambos módulos.
- [ ] Pruebas unitarias pasan.
- [ ] Pruebas instrumentadas pasan en reloj y teléfono.
- [ ] Las dos apps se recorrieron en español y en inglés.
- [ ] Lint no contiene errores bloqueantes.
- [ ] La variante release inicia y no está marcada como depurable.
- [ ] Se probaron Gboard/reloj, manos libres/reloj y manos libres/teléfono.
- [ ] Se probaron reloj sin teléfono, permisos negados, API key ausente, cuota agotada y reconexión.
- [ ] Se probó al menos un dispositivo adicional o se documentó claramente el alcance limitado.
- [ ] Se actualizó `docs/SUPPORTED_DEVICES.md` con la matriz real de pruebas.

Comandos sugeridos:

```powershell
.\gradlew.bat :wear:testDebugUnitTest :mobile:testDebugUnitTest
.\gradlew.bat :wear:lintRelease :mobile:lintRelease
.\gradlew.bat :wear:assembleRelease :mobile:assembleRelease
```

## Privacidad y contenido

- [ ] La app explica para qué necesita Micrófono y Contactos.
- [ ] La ficha y el formulario Data safety coinciden con el comportamiento real y terceros.
- [ ] La política menciona Gemini, Gboard/servicio de reconocimiento, Google Home y el puente por ADB.
- [ ] Se avisa de que Google Home no funciona con las APK publicadas.
- [ ] Existe descargo «no oficial/no afiliado».
- [ ] Capturas y textos no contienen nombres, números, API keys ni conversaciones reales.
- [ ] Se revisaron nombre, icono y recursos para evitar confusión de marca.

## Artefactos

- [ ] Firmar los dos APK con el mismo certificado que la versión anterior.
- [ ] Comprobar que ninguno contiene claves de API ni datos personales, e instalarlos en equipos limpios.
- [ ] Renombrar:
  - `MultiAsistente-reloj-X.Y.Z.apk`
  - `MultiAsistente-telefono-X.Y.Z.apk`
- [ ] Generar `SHA256SUMS.txt`.
- [ ] Verificar las firmas con `apksigner verify --verbose --print-certs`.
- [ ] Instalar los APK finales encima de la release anterior y desde cero.

Ejemplo para checksums:

```powershell
Get-FileHash .\MultiAsistente-*-X.Y.Z.apk -Algorithm SHA256
```

## GitHub

- [ ] Repositorio sin `local.properties`, `.idea`, keystores ni APK fuera de Releases.
- [ ] README, privacidad, seguridad, contribuciones y changelog revisados.
- [ ] Issues y Discussions configurados según el soporte disponible.
- [ ] Crear tag firmado o verificable `vX.Y.Z` sobre el commit exacto.
- [ ] Crear GitHub Release y adjuntar los dos APK y `SHA256SUMS.txt`. Los APK no van dentro de Git.
- [ ] Escribir cambios, requisitos, limitaciones y ruta de actualización.
- [ ] Conservar una copia segura de los artefactos y clave de firma.

## Después de publicar

- [ ] Instalar desde los archivos descargados de GitHub, no desde la carpeta local.
- [ ] Comprobar los checksums publicados.
- [ ] Vigilar reportes de fallos, cuotas, permisos y compatibilidad.
- [ ] Publicar correcciones con nuevo `versionCode`; nunca sustituir silenciosamente un APK de una
      release existente.

## El asistente de instalación

1. `powershell -File tools\instalador\pruebas.ps1`: no necesita equipos.
2. `powershell -File tools\instalador\armar.ps1 -Apks <carpeta>`: exige que las dos APK coincidan con `SHA256SUMS.txt` y que ADB lleve la firma de Google.
3. Añade a `SHA256SUMS.txt` las huellas del `.exe` y de `puente.ps1`, y cambia la versión en la [guía paso a paso](GUIA_PASO_A_PASO.md), [README](../README.md) e [inglés](ENGLISH.md).
