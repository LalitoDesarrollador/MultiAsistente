# Activa en el telefono el ayudante que une el reloj con Gemini Live y Duet. Con la app vinculada, ella lo repite sola al reiniciar el telefono.
# Uso: puente.ps1            activa o reinicia
#      puente.ps1 -Vincular  una sola vez, para que la app active el puente sin la laptop
#      puente.ps1 -Desvincular  se la quita
#      puente.ps1 -Estado    dice si esta activo
#      puente.ps1 -Detener   cuelga si hay llamada y lo apaga
#      puente.ps1 -Registro  muestra lo que ha hecho: estados, tiempos y volumen, nunca lo que se dijo
#      -Serial <serie>       elige el telefono si hay varios conectados
param([switch]$Detener, [switch]$Estado, [switch]$Registro, [switch]$Vincular, [switch]$Desvincular, [string]$Serial)
[Console]::OutputEncoding = [Text.Encoding]::UTF8
# Primero el adb que este junto a este archivo: asi basta con dejarlo en la carpeta de Platform Tools, sin instalar nada.
$adb = @("$PSScriptRoot\adb.exe", "$PSScriptRoot\platform-tools\adb.exe", (Get-Command adb -ErrorAction SilentlyContinue).Source,
  "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe") | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $adb) { Write-Host 'Falta ADB. Descarga Platform Tools de https://developer.android.com/tools/releases/platform-tools y pon este archivo en la misma carpeta que adb.exe.'; exit 1 }
# El @() de fuera es necesario: sin el, PowerShell convierte una lista de un elemento en texto.
$series = @(if ($Serial) { $Serial } else {
  & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice\s*$' } | ForEach-Object { ($_ -split '\s+')[0] } |
    Where-Object { (& $adb -s $_ shell getprop ro.build.characteristics) -notmatch 'watch' }
})
if ($series.Count -eq 0) { Write-Host 'No encuentro el telefono. Conectalo por USB y acepta la depuracion.'; exit 1 }
if ($series.Count -gt 1) { Write-Host "Hay varios telefonos conectados. Elige uno con -Serial: $($series -join ', ')"; exit 1 }
$s = $series[0]
function En([string]$orden) { (& $adb -s $s shell $orden) -join ' ' }
$correr = 'CLASSPATH=$(pm path com.oficial.gemini | head -n 1 | cut -d: -f2) app_process /system/bin com.oficial.gemini.puente.Ayudante'
# Los corchetes evitan que pgrep se encuentre a si mismo.
$buscar = "pgrep -f 'gemini.puente.[A]yudante'"
if (-not (En 'pm path com.oficial.gemini')) { Write-Host 'Falta instalar la app en el telefono.'; exit 1 }
# La 2.2.0 no entiende ordenes: preguntarle algo arranca un segundo ayudante. Solo se enciende y se apaga. Se mira el nombre y no el
# numero, porque la copia para volver atras lleva un numero mayor.
if ((En 'dumpsys package com.oficial.gemini 2>/dev/null | grep -m1 versionName=') -match 'versionName=2\.2\.') {
  $vivo = En $buscar
  if ($Registro) { Write-Host 'La 2.2.0 no guarda registro.'; exit 0 }
  if ($Estado) { Write-Host "Puente: $(if ($vivo) { 'encendido' } else { 'apagado' }) (2.2.0)"; exit 0 }
  if ($vivo) { En "kill $vivo" | Out-Null; Start-Sleep -Milliseconds 700 }
  if ($Detener) { Write-Host 'Puente detenido.'; exit 0 }
  En "setsid nohup sh -c '$correr' >/dev/null 2>&1 </dev/null &" | Out-Null
  Start-Sleep -Seconds 4
  if (En $buscar) { Write-Host 'Puente activo (2.2.0). Ya puedes desconectar el cable. No apagues la depuracion USB ni cambies el modo USB (Transferir archivos): eso lo apaga.'; exit 0 }
  Write-Host 'El puente no arranco. Desbloquea el telefono y repite.'; exit 1
}
$proveedor = 'content call --uri content://com.oficial.gemini.puente'
if ($Desvincular) {
  En "$proveedor --method desvincular" | Out-Null
  En 'pm revoke com.oficial.gemini android.permission.WRITE_SECURE_SETTINGS' | Out-Null
  Write-Host 'La app ya no puede activar el puente sola. Para olvidar tambien su clave: Depuracion inalambrica > Multi Asistente > Olvidar.'; exit 0
}
if ($Vincular) {
  if ((En 'dumpsys package com.oficial.gemini | grep -c WRITE_SECURE_SETTINGS') -eq '0') { Write-Host 'Esta version de la app aun no sabe activarse sola. Actualizala.'; exit 1 }
  if ((En 'dumpsys window | grep -c mDreamingLockscreen=true') -ne '0') { Write-Host 'Desbloquea el telefono y repite.'; exit 1 }
  # La app crea su clave dentro del telefono y se la ensena a ADB, que solo pregunta por claves nuevas en su puerto de red: se abre y se cierra aqui.
  if ($s -match ':\d+$|_adb-tls-connect') { Write-Host 'Para vincular con este archivo hace falta el cable USB. Sin cable lo hace el asistente de instalacion.'; exit 1 }
  $cable = $s -notmatch '^emulator-'
  try {
    if ($cable) { & $adb -s $s tcpip 5555 | Out-Null; Start-Sleep -Seconds 2; & $adb -s $s wait-for-device }
    Write-Host 'En el telefono: marca "Permitir siempre desde este equipo" y toca Permitir.'
    $r = En "$proveedor --method vincular --arg 5555"
  } finally { if ($cable) { & $adb -s $s usb | Out-Null; Start-Sleep -Seconds 2; & $adb -s $s wait-for-device } }
  if ($r -notmatch 'listo=true') { Write-Host "No quedo vinculada. Repite y acepta el aviso del telefono. ($r)"; exit 1 }
  En 'pm grant com.oficial.gemini android.permission.WRITE_SECURE_SETTINGS' | Out-Null
  Write-Host 'Vinculada. Ahora activa el puente ella sola. Si el telefono pregunta por la red Wi-Fi, acepta (marca "Permitir siempre en esta red" solo si es tuya).'
  $r = En "$proveedor --method activar"
  if ($r -match 'resultado=ACTIVO') {
    Write-Host 'Listo: puente activo, y la app lo activara sola al reiniciar el telefono. Deja encendida la depuracion USB.'
    if ((En 'settings get global adb_allowed_connection_time') -ne '0') { Write-Host 'Android olvida esta vinculacion a los 7 dias. Para evitarlo, enciende en Opciones de desarrollador el ajuste que inhabilita el tiempo de espera de autorizacion de ADB.' }
    exit 0
  }
  if ($r -match 'RECHAZADA') { Write-Host 'Falto marcar "Permitir siempre desde este equipo". Repite.' }
  elseif ($r -match 'SIN_WIFI') { Write-Host 'Conecta el telefono a la Wi-Fi y toca "Activar el puente" en la app.' }
  else { Write-Host "Quedo vinculada, pero no pudo activar el puente. Tocalo en la app: ahi dice que falta. ($r)" }
  exit 1
}
if ($Registro) { & $adb -s $s shell cat /data/local/tmp/puente.log; exit 0 }
if ($Estado) { Write-Host "Puente: $(En "$correr estado")"; exit 0 }
if (En $buscar) {
  $r = En "$correr detener"
  if ($r -match 'no pude colgar') { Write-Host 'Hay una llamada que no pude colgar. Terminala en el telefono y repite.'; exit 1 }
  Start-Sleep -Milliseconds 500
  $vivo = En $buscar # version antigua o bloqueado: no atiende ordenes
  if ($vivo) { En "kill $vivo" | Out-Null; Start-Sleep -Milliseconds 700 }
}
if ($Detener) { Write-Host 'Puente detenido.'; exit 0 }
# Si Android mata al ayudante en plena llamada, vuelve a arrancar solo y la cuelga; una salida normal no lo reinicia.
$bucle = 'for i in 1 2 3 4 5; do ' + $correr + '; [ $? -gt 128 ] || break; sleep 1; done'
En "setsid nohup sh -c '$bucle' >/dev/null 2>&1 </dev/null &" | Out-Null
for ($i = 0; $i -lt 12; $i++) {
  Start-Sleep -Seconds 1
  if ((En "$correr estado") -match 'listo|en llamada') { Write-Host 'Puente activo. Ya puedes desconectar el cable. No apagues la depuracion USB ni cambies el modo USB (Transferir archivos): eso lo apaga.'; exit 0 }
}
Write-Host 'El puente no arranco. Desbloquea el telefono y repite.'; exit 1
