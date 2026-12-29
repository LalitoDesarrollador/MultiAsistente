# Lo que el asistente les pide a los equipos por ADB. Sin ventana, para poder probarlo solo (pruebas.ps1).
$PAQUETE = 'com.oficial.gemini'
$PROVEEDOR = "content call --uri content://$PAQUETE.puente"

# Un servidor propio: no choca con otra versión de ADB que ya esté abierta y se puede cerrar al terminar.
function Start-Adb([string]$adb) {
  # Se arranca aparte porque el servidor se queda con las salidas de quien lo arranca, y habría que esperarlo para siempre.
  $i = New-Object Diagnostics.ProcessStartInfo $adb, 'start-server'
  $i.UseShellExecute = $true; $i.WindowStyle = 'Hidden'
  $p = [Diagnostics.Process]::Start($i); [void]$p.WaitForExit(20000)
}

function Invoke-Adb([string]$adb, [string[]]$con, [int]$segundos = 30) {
  $i = New-Object Diagnostics.ProcessStartInfo $adb, (($con | ForEach-Object { '"' + $_.Replace('"', '\"') + '"' }) -join ' ')
  $i.UseShellExecute = $false; $i.CreateNoWindow = $true; $i.RedirectStandardOutput = $true; $i.RedirectStandardError = $true
  $i.StandardOutputEncoding = $i.StandardErrorEncoding = [Text.Encoding]::UTF8
  $p = [Diagnostics.Process]::Start($i)
  $o = $p.StandardOutput.ReadToEndAsync(); $e = $p.StandardError.ReadToEndAsync()
  if (-not $p.WaitForExit($segundos * 1000)) { try { $p.Kill() } catch {}; return @{ codigo = -1; salida = 'tiempo agotado' } }
  [void][Threading.Tasks.Task]::WaitAll(@($o, $e), 3000)
  @{ codigo = $p.ExitCode; salida = (@($o, $e) | Where-Object { $_.IsCompleted } | ForEach-Object { $_.Result }) -join '' }
}
function Get-Dato([string]$adb, [string]$serie, [string]$orden, [int]$segundos = 10) { (Invoke-Adb $adb @('-s', $serie, 'shell', $orden) $segundos).salida.Trim() }

function ConvertFrom-Devices([string]$texto) {
  foreach ($l in $texto -split "`r?`n") {
    if ($l -match '^(?<s>\S.*?)\s+(?<e>device|unauthorized|offline|authorizing|connecting|recovery|sideload|no permissions.*)\s*$') { @{ serie = $Matches.s; estado = $Matches.e } }
  }
}
# Los equipos de la red que tienen abierta la pantalla del código (pairing) o encendida la depuración inalámbrica (connect).
function ConvertFrom-Mdns([string]$texto) {
  foreach ($l in $texto -split "`r?`n") {
    if ($l -match '_adb-tls-(?<t>pairing|connect)\._tcp\S*\s+(?<d>\d{1,3}(?:\.\d{1,3}){3}:\d+)') { @{ tipo = $Matches.t; direccion = $Matches.d } }
  }
}

# El teléfono y el reloj que hay ahora, y por qué falta alguno. Un mismo equipo puede salir varias veces (cable, Wi-Fi): cuenta una y manda el cable.
function Get-Equipos([string]$adb) {
  $r = @{ telefono = $null; reloj = $null; telefonos = 0; relojes = 0; sinPermiso = $false; sinRespuesta = $false; codigos = @(); otroAdb = $false }
  $vistos = @{}
  foreach ($d in @(ConvertFrom-Devices (Invoke-Adb $adb @('devices') 10).salida)) {
    # Solo para pruebas: así no se tocan los demás equipos conectados.
    if ($env:MULTIASISTENTE_SOLO -and $d.serie -notmatch $env:MULTIASISTENTE_SOLO) { continue }
    $porRed = $d.serie -match ':\d+$|_adb-tls-connect'
    if ($d.estado -ne 'device') {
      if (-not $porRed) { if ($d.estado -match 'unauthorized|authorizing') { $r.sinPermiso = $true } else { $r.sinRespuesta = $true } }
      continue
    }
    $p = (Get-Dato $adb $d.serie 'for p in ro.build.characteristics ro.product.manufacturer ro.product.model ro.build.version.release ro.build.version.sdk ro.serialno; do getprop $p; done; settings get global adb_enabled') -split "`r?`n"
    if ($p.Count -lt 7) { continue }
    $marca = $p[1].Trim(); $modelo = $p[2].Trim(); $id = $p[5].Trim()
    $cual = if ($p[0] -match 'watch') { 'reloj' } else { 'telefono' }
    $e = @{ serie = $d.serie; id = $id; porRed = $porRed; android = $p[3].Trim(); api = [int]$p[4]; usb = $p[6].Trim() -eq '1'
      nombre = if ($modelo -like "$marca*") { $modelo } else { "$marca $modelo" } }
    if (-not $vistos["$cual $id"]) { $vistos["$cual $id"] = $true; $r[$(if ($cual -eq 'reloj') { 'relojes' } else { 'telefonos' })]++; if (-not $r[$cual]) { $r[$cual] = $e } }
    elseif ($r[$cual].id -eq $id -and -not $porRed) { $r[$cual] = $e }
  }
  if (-not $env:MULTIASISTENTE_SOLO) { $r.codigos = @(ConvertFrom-Mdns (Invoke-Adb $adb @('mdns', 'services') 10).salida | Where-Object { $_.tipo -eq 'pairing' } | ForEach-Object { $_.direccion } | Select-Object -Unique) }
  # Por cable, Windows solo deja que un ADB use el teléfono: si no aparece, puede tenerlo otro programa.
  if (-not $r.telefono) { $r.otroAdb = [bool](Get-Process adb -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path -ne $adb }) }
  $r
}

# causa: firma (hay otra con distinta firma), nueva (la instalada es posterior), espacio, bloqueado u otro.
function Install-Apk([string]$adb, [string]$serie, [string]$apk) {
  $s = (Invoke-Adb $adb @('-s', $serie, 'install', '-r', $apk) 300).salida
  $r = if ($s -match '(?m)^Success') { 'ok' }
    elseif ($s -match 'UPDATE_INCOMPATIBLE|INCONSISTENT_CERTIFICATES|signatures do not match') { 'firma' }
    elseif ($s -match 'VERSION_DOWNGRADE') { 'nueva' }
    elseif ($s -match 'INSUFFICIENT_STORAGE|not enough space') { 'espacio' }
    elseif ($s -match 'USER_RESTRICTED|VERIFICATION_FAILURE|ABORTED') { 'bloqueado' }
    else { 'otro' }
  @{ ok = $r -eq 'ok'; causa = $r; detalle = if ($s -match '(INSTALL_[A-Z_]+)' -or $s -match '(?m)(error: .*)$') { $Matches[1].Trim() } else { '' } }
}
function Uninstall-App([string]$adb, [string]$serie) { @{ ok = (Invoke-Adb $adb @('-s', $serie, 'uninstall', $PAQUETE) 60).salida -match 'Success' } }
function Open-App([string]$adb, [string]$serie) {
  [void](Get-Dato $adb $serie ('input keyevent 224; am start -n $(cmd package resolve-activity --brief ' + $PAQUETE + ' | tail -n 1)') 15)
}
# La esfera de Gemini pide el micrófono al entrar; la de Privado abre antes el dictado y confunde. Con el permiso ya dado no se abre, porque empezaría una llamada.
function Request-Microfono([string]$adb, [string]$serie) {
  if (Test-Microfono $adb) { return }
  [void](Get-Dato $adb $serie ('input keyevent 224; am start -S -n $(cmd package resolve-activity --brief ' + $PAQUETE + ' | tail -n 1) --ei pagina 0') 15)
}
function Open-Pagina([string]$adb, [string]$serie, [string]$url) { [void](Get-Dato $adb $serie "input keyevent 224; am start -a android.intent.action.VIEW -d '$url'" 15) }

# Acepta "192.168.1.20:41234" y los descuidos normales: espacios, coma o punto en lugar de dos puntos.
function ConvertTo-Direccion([string]$texto) {
  if ($texto -match '^\s*(\d{1,3}(?:\.\d{1,3}){3})\s*[:.,; ]\s*(\d{2,5})\s*$' -and [int]$Matches[2] -le 65535) {
    $ip, $puerto = $Matches[1], $Matches[2]
    if (-not (($ip -split '\.') | Where-Object { [int]$_ -gt 255 })) { "${ip}:$puerto" }
  }
}

# Vincula y busca el segundo puerto solo. causa: codigo, red, otroequipo (vinculó el que no era) o puerto (hay que pedir la otra dirección).
function Connect-Codigo([string]$adb, [string]$cual, [string]$direccion, [string]$codigo) {
  $antes = Get-Equipos $adb
  $s = (Invoke-Adb $adb @('pair', $direccion, $codigo) 30).salida
  if ($s -notmatch 'Successfully paired') { return @{ ok = $false; causa = if ($s -match 'Wrong password|pairing code|protocol fault') { 'codigo' } else { 'red' } } }
  $ip = ($direccion -split ':')[0]; $otro = if ($cual -eq 'reloj') { 'telefono' } else { 'reloj' }
  for ($i = 0; $i -lt 8; $i++) {
    $a = @(ConvertFrom-Mdns (Invoke-Adb $adb @('mdns', 'services') 10).salida | Where-Object { $_.tipo -eq 'connect' -and $_.direccion -like "${ip}:*" }) | Select-Object -First 1
    if ($a) { [void](Invoke-Adb $adb @('connect', $a.direccion) 15) }
    $r = Get-Equipos $adb
    if ($r[$cual]) { return @{ ok = $true } }
    if ($r[$otro] -and -not $antes[$otro]) { return @{ ok = $false; causa = 'otroequipo' } }
    Start-Sleep -Seconds 1
  }
  @{ ok = $false; causa = 'puerto' }
}
function Connect-Puerto([string]$adb, [string]$cual, [string]$direccion) {
  [void](Invoke-Adb $adb @('connect', $direccion) 20)
  @{ ok = [bool](Get-Equipos $adb)[$cual]; causa = 'red' }
}

# $null = el equipo no está conectado: no es lo mismo que «todavía no».
function Test-Microfono([string]$adb) { $w = (Get-Equipos $adb).reloj; if ($w) { (Get-Dato $adb $w.serie "dumpsys package $PAQUETE") -match 'RECORD_AUDIO: granted=true' } }
function Test-SinCaducidad([string]$adb) { $t = (Get-Equipos $adb).telefono; if ($t) { (Get-Dato $adb $t.serie 'settings get global adb_allowed_connection_time') -eq '0' } }
# Las dos apps oficiales que usa el puente.
function Get-Oficiales([string]$adb) {
  $t = (Get-Equipos $adb).telefono; if (-not $t) { return @{ telefono = $null } }
  $s = Get-Dato $adb $t.serie 'pm path com.google.android.googlequicksearchbox >/dev/null && echo G; pm path com.anthropic.aibo >/dev/null && echo D'
  @{ telefono = $t; gemini = $s -cmatch 'G'; duet = $s -cmatch 'D' }
}
# Lo que quedó de verdad, para la última pantalla. $null = no se pudo mirar.
function Get-Resumen([string]$adb) {
  $r = Get-Equipos $adb; $f = @{ telefono = $null; reloj = $null; microfono = $null; puente = $null; caducidad = $null }
  if ($r.telefono) {
    $f.telefono = [bool](Get-Dato $adb $r.telefono.serie "pm path $PAQUETE")
    $f.puente = (Get-Dato $adb $r.telefono.serie ('CLASSPATH=$(pm path ' + $PAQUETE + " | head -n 1 | cut -d: -f2) app_process /system/bin $PAQUETE.puente.Ayudante estado") 15) -match 'listo|en llamada'
    $f.caducidad = (Get-Dato $adb $r.telefono.serie 'settings get global adb_allowed_connection_time') -eq '0'
  }
  if ($r.reloj) { $s = Get-Dato $adb $r.reloj.serie "dumpsys package $PAQUETE"; $f.reloj = $s -match 'versionName='; $f.microfono = $s -match 'RECORD_AUDIO: granted=true' }
  $f
}

# Espera a que vuelva el mismo teléfono, por donde sea, después de reiniciar su ADB. Devuelve su serie de ahora.
function Wait-Telefono([string]$adb, [string]$id, [string]$direccion = '', [int]$segundos = 25) {
  $fin = (Get-Date).AddSeconds($segundos)
  do {
    Start-Sleep -Milliseconds 1500
    if ($direccion) { [void](Invoke-Adb $adb @('connect', $direccion) 6) }
    else { foreach ($a in @(ConvertFrom-Mdns (Invoke-Adb $adb @('mdns', 'services') 6).salida | Where-Object { $_.tipo -eq 'connect' })) { [void](Invoke-Adb $adb @('connect', $a.direccion) 6) } }
    $t = (Get-Equipos $adb).telefono
    if ($t -and $t.id -eq $id) { return $t.serie }
  } while ((Get-Date) -lt $fin)
}

# Lo mismo que puente.ps1 -Vincular, pero también sin cable. causa: bloqueado, siempre, wifi, aviso, activar o perdido. abierto: no se vio cerrado el puerto 5555.
function Connect-Puente([string]$adb) {
  $t = (Get-Equipos $adb).telefono; if (-not $t) { return @{ ok = $false; causa = 'perdido' } }
  $s = $t.serie; $emulador = $s -match '^emulator-'
  if ((Get-Dato $adb $s 'dumpsys window | grep -c mDreamingLockscreen=true') -ne '0') { return @{ ok = $false; causa = 'bloqueado' } }
  $ip = if ((Get-Dato $adb $s 'ip -4 addr show wlan0') -match 'inet (\d+(?:\.\d+){3})') { $Matches[1] }
  if (-not $ip -and -not $emulador) { return @{ ok = $false; causa = 'wifi' } }
  $r = ''; $abierto = $false; $perdido = $false
  try {
    # La app crea su clave dentro del teléfono y se la enseña a ADB, que solo pregunta por claves nuevas en su puerto de red: se abre y se cierra aquí.
    if (-not $emulador) {
      $abierto = $true; [void](Invoke-Adb $adb @('-s', $s, 'tcpip', '5555') 15)
      $s = Wait-Telefono $adb $t.id $(if ($t.porRed) { "${ip}:5555" }); $perdido = -not $s
    }
    if (-not $perdido) { $r = Get-Dato $adb $s "$PROVEEDOR --method vincular --arg 5555" 110 }
    # Se concede aquí, con la conexión segura: si después no vuelve, basta con tocar «Activar el puente» en la app.
    if ($r -match 'listo=true') { [void](Get-Dato $adb $s "pm grant $PAQUETE android.permission.WRITE_SECURE_SETTINGS") }
  } finally { if ($abierto) { $v = Restore-Telefono $adb $t.id $ip; $s = $v.serie; $abierto = -not $v.cerrado } }
  if ($perdido) { return @{ ok = $false; causa = 'perdido'; abierto = $abierto } }
  if ($r -notmatch 'listo=true') { return @{ ok = $false; causa = 'aviso'; abierto = $abierto } }
  if (-not $s) { return @{ ok = $false; causa = 'activar'; abierto = $abierto } }
  $r = Get-Dato $adb $s "$PROVEEDOR --method activar" 110
  $c = switch -Regex ($r) { 'resultado=ACTIVO' { 'ok'; break } 'RECHAZADA' { 'siempre'; break } 'SIN_WIFI' { 'wifi'; break } default { 'activar' } }
  @{ ok = $c -eq 'ok'; causa = $c; abierto = $abierto }
}
# Cierra el puerto 5555 y comprueba que se cerró. serie = con la que vuelve el teléfono; cerrado = se vio cerrado, no se supone.
function Restore-Telefono([string]$adb, [string]$id, [string]$ip) {
  for ($i = 0; $i -lt 2; $i++) {
    $t = (Get-Equipos $adb).telefono
    $s = if ($t -and $t.id -eq $id) { $t.serie } else { Wait-Telefono $adb $id "${ip}:5555" 12 }
    if ($s) { [void](Invoke-Adb $adb @('-s', $s, 'usb') 15) }
    [void](Invoke-Adb $adb @('disconnect', "${ip}:5555") 6)
    $s = Wait-Telefono $adb $id
    if ($s) { $cerrado = (Get-Dato $adb $s 'echo p=$(getprop service.adb.tcp.port)') -match '^p=(0|-1)?$' }
    else { $cerrado = (Invoke-Adb $adb @('connect', "${ip}:5555") 8).salida -match '10061|refused' }
    if ($cerrado) { break }
  }
  @{ serie = $s; cerrado = [bool]$cerrado }
}
