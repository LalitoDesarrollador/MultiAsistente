# Pruebas del asistente sin equipos: ADB se sustituye por respuestas escritas. Uso: powershell -File tools\instalador\pruebas.ps1
. "$PSScriptRoot\equipos.ps1"
$script:mal = 0; $script:bien = 0
function Es($que, $esperado, $real) { if ("$esperado" -ceq "$real") { $script:bien++ } else { $script:mal++; Write-Host "MAL  $que`n     esperado: $esperado`n     real:     $real" } }
# $equipos: serie, estado, características, id y API. $responde: texto de la orden -> respuesta.
$script:equipos = @(); $script:responde = [ordered]@{}; $script:ordenes = @(); $script:anuncios = ''
function Invoke-Adb($adb, [string[]]$con, $segundos) {
  $o = $con -join ' '; $script:ordenes += $o
  foreach ($k in $responde.Keys) { if ($o -match $k) { $v = $responde[$k]; if ($v -is [scriptblock]) { $v = & $v }; if ($null -ne $v) { return @{ codigo = 0; salida = $v } } } }
  if ($o -eq 'devices') { return @{ codigo = 0; salida = "List of devices attached`r`n" + (($equipos | ForEach-Object { "$($_[0])`t$($_[1])" }) -join "`r`n") + "`r`n" } }
  if ($o -eq 'mdns services') { return @{ codigo = 0; salida = "List of discovered mdns services`n$anuncios" } }
  if ($o -match '^-s (.+?) shell for p in') { $q = $equipos | Where-Object { $_[0] -eq $Matches[1] }; return @{ codigo = 0; salida = "$($q[2])`nsamsung`nSM-S938B`n17`n$($q[4])`n$($q[3])`n1`n" } }
  @{ codigo = 0; salida = '' }
}
function Start-Sleep { }
function Preparar($e, $r = [ordered]@{}, $a = '') { $script:equipos = $e; $script:responde = $r; $script:anuncios = $a; $script:ordenes = @() }
$USB = @('ABC', 'device', 'nosdcard', 'ABC', 37); $WIFI = @('192.168.1.5:40000', 'device', 'nosdcard', 'ABC', 37); $W = @('192.168.1.6:41000', 'device', 'nosdcard,watch', 'REL', 34)

foreach ($c in @(@('192.168.1.20:41234', '192.168.1.20:41234'), @(' 192.168.1.20 41234 ', '192.168.1.20:41234'), @('192.168.1.20.41234', '192.168.1.20:41234'), @('192.168.1.20', ''), @('192.168.1.300:41234', ''), @('192.168.1.20:99999', ''), @('hola', ''), @('', ''))) { Es "direccion '$($c[0])'" $c[1] (ConvertTo-Direccion $c[0]) }

Preparar @(); $r = Get-Equipos 'adb'; Es 'sin equipos' '0 0' "$($r.telefonos) $($r.relojes)"
Preparar @(, @('ABC', 'unauthorized')); Es 'sin autorizar' $true (Get-Equipos 'adb').sinPermiso
Preparar @(, @('ABC', 'offline')); Es 'no contesta' $true (Get-Equipos 'adb').sinRespuesta
Preparar @($WIFI, $USB, $W) @{} "adb-REL-x`t_adb-tls-pairing._tcp`t192.168.1.6:37000`nadb-REL-x`t_adb-tls-connect._tcp`t192.168.1.6:41000"
$r = Get-Equipos 'adb'; Es 'el mismo por cable y Wi-Fi cuenta una vez' '1 ABC False' "$($r.telefonos) $($r.telefono.serie) $($r.telefono.porRed)"; Es 'reloj' $W[0] $r.reloj.serie; Es 'pantalla del codigo' '192.168.1.6:37000' $r.codigos; Es 'nombre' 'samsung SM-S938B' $r.telefono.nombre
Preparar @($USB, @('XYZ', 'device', 'nosdcard', 'XYZ', 36)); Es 'dos telefonos' 2 (Get-Equipos 'adb').telefonos
Preparar @($USB, @('192.168.1.6:41000', 'device', 'watch', 'ABC', 34)); $r = Get-Equipos 'adb'; Es 'telefono y reloj con la misma serie' '1 1' "$($r.telefonos) $($r.relojes)"
Preparar @($USB, @('XYZ', 'device', 'nosdcard', 'XYZ', 36)); $env:MULTIASISTENTE_SOLO = '^XYZ$'; Es 'filtro de pruebas' 'XYZ' (Get-Equipos 'adb').telefono.serie; $env:MULTIASISTENTE_SOLO = ''

foreach ($c in @(@("Performing Streamed Install`nSuccess", 'ok'), @('adb: failed to install a.apk: Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: x]', 'firma'), @('Failure [INSTALL_FAILED_VERSION_DOWNGRADE]', 'nueva'), @('Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]', 'espacio'), @('Failure [INSTALL_FAILED_USER_RESTRICTED: x]', 'bloqueado'), @('error: closed', 'otro'))) {
  Preparar @(, $USB) ([ordered]@{ ' install ' = $c[0] }); Es "instalar: $($c[1])" $c[1] (Install-Apk 'adb' 'ABC' 'a.apk').causa
}

Preparar @(, $USB) ([ordered]@{ ' install ' = 'adb: failed to install C:\casa\a.apk: Failure [INSTALL_FAILED_X: b]' }); Es 'el detalle no lleva rutas' 'INSTALL_FAILED_X' (Install-Apk 'adb' 'ABC' 'a.apk').detalle
Preparar @(, $W) ([ordered]@{ 'dumpsys package' = 'RECORD_AUDIO: granted=true' }); Request-Microfono 'adb' $W[0]; Es 'con permiso no abre la esfera' 0 @($ordenes | Where-Object { $_ -match 'am start' }).Count

Preparar @(, $W); Es 'reloj sin permiso' $false (Test-Microfono 'adb'); Preparar @(); Es 'sin reloj no es lo mismo' $true ($null -eq (Test-Microfono 'adb')); Es 'sin telefono tampoco' $true ($null -eq (Test-SinCaducidad 'adb'))

Preparar @() ([ordered]@{ '^pair' = 'Failed: Wrong password or connection was dropped.' }); Es 'codigo malo' 'codigo' (Connect-Codigo 'adb' 'reloj' '192.168.1.6:37000' '123456').causa
Preparar @() ([ordered]@{ '^pair' = 'error: failed to connect' }); Es 'no lo alcanza' 'red' (Connect-Codigo 'adb' 'reloj' '192.168.1.6:37000' '123456').causa
Preparar @() ([ordered]@{ '^pair' = 'Successfully paired to x' }); Es 'falta el otro puerto' 'puerto' (Connect-Codigo 'adb' 'reloj' '192.168.1.6:37000' '123456').causa
Preparar @() ([ordered]@{ '^pair' = 'Successfully paired to x'; '^connect 192.168.1.6:41000' = { $script:equipos = @(, $W); 'connected' } }) "a`t_adb-tls-connect._tcp`t192.168.1.6:41000"
Es 'vincula solo con el codigo' $true (Connect-Codigo 'adb' 'reloj' '192.168.1.6:37000' '123456').ok
Preparar @() ([ordered]@{ '^pair' = 'Successfully paired to x'; '^connect' = { $script:equipos = @(, $W); 'connected' } }) "a`t_adb-tls-connect._tcp`t192.168.1.6:41000"
Es 'vinculo el que no era' 'otroequipo' (Connect-Codigo 'adb' 'telefono' '192.168.1.6:37000' '123456').causa

# El puente por cable y sin cable: siempre debe cerrar el puerto 5555, pase lo que pase.
$base = { param($vincular, $activar) [ordered]@{ 'mDreaming' = '0'; 'addr show' = 'inet 192.168.1.5/24'; 'service.adb.tcp.port' = 'p=0'; 'method vincular' = $vincular; 'method activar' = $activar } }
Preparar @(, $USB) (& $base 'Result: Bundle[{listo=true}]' 'resultado=ACTIVO'); $r = Connect-Puente 'adb'
Es 'puente por cable' 'ok ' "$($r.causa) $($r.detalle)"; Es 'cierra 5555' 1 @($ordenes | Where-Object { $_ -match ' usb$' }).Count; Es 'permiso antes de cerrar' $true ([array]::IndexOf($ordenes, ($ordenes -match 'pm grant')[0]) -lt [array]::IndexOf($ordenes, ($ordenes -match ' usb$')[0]))
Preparar @(, $USB) (& $base 'listo=false, causa=nadie acepto' ''); $r = Connect-Puente 'adb'; Es 'nadie acepta' 'aviso 1' "$($r.causa) $(@($ordenes | Where-Object { $_ -match ' usb$' }).Count)"
Preparar @(, $USB) (& $base 'listo=true' 'resultado=RECHAZADA'); Es 'falta Permitir siempre' 'siempre' (Connect-Puente 'adb').causa
$q = & $base 'listo=true' 'resultado=ACTIVO'; $q.Remove('mDreaming'); $q.Insert(0, 'mDreaming', '1'); Preparar @(, $USB) $q; $r = Connect-Puente 'adb'; Es 'bloqueado no toca nada' 'bloqueado 0' "$($r.causa) $(@($ordenes | Where-Object { $_ -match 'tcpip| usb$' }).Count)"
$q = & $base 'listo=true' 'resultado=ACTIVO'
# Como el ADB real (visto en Android 17): contesta «error: closed», la conexión de antes queda sin respuesta y el puerto cambia.
$q['tcpip 5555'] = { $script:equipos = @(, @('192.168.1.5:40000', 'offline', '', '', 0)); 'error: closed' }; $q['^connect 192.168.1.5:5555'] = { $script:equipos = @(, @('192.168.1.5:5555', 'device', 'nosdcard', 'ABC', 37)); 'connected' }
$q[' usb$'] = { $script:equipos = @(); $script:anuncios = "a`t_adb-tls-connect._tcp`t192.168.1.5:40777"; 'restarting' }; $q['^connect 192.168.1.5:40777'] = { $script:equipos = @(, @('192.168.1.5:40777', 'device', 'nosdcard', 'ABC', 37)); 'connected' }
Preparar @(, $WIFI) $q; $r = Connect-Puente 'adb'; Es 'puente sin cable, con otro puerto al volver' 'ok False' "$($r.causa) $($r.abierto)"
Es 'vincula por la conexion viva' 1 @($ordenes | Where-Object { $_ -match '^-s 192.168.1.5:5555 shell .*vincular' }).Count
Es 'activa por la conexion nueva' 1 @($ordenes | Where-Object { $_ -match '^-s 192.168.1.5:40777 shell .*activar' }).Count
function Get-Date { $script:hora = $script:hora.AddSeconds(3); $script:hora }; $script:hora = [datetime]'2026-01-01'
$q[' usb$'] = { $script:equipos = @(); 'restarting' }; Preparar @(, $WIFI) $q; Es 'no vuelve la Wi-Fi: se activa en la app' 'activar' (Connect-Puente 'adb').causa
$q[' usb$'] = 'error: closed'; $q['service.adb.tcp.port'] = 'p=5555'; Preparar @(, $WIFI) $q; $r = Connect-Puente 'adb'; Es 'si el 5555 no se cierra, insiste y lo dice' 'ok True 2' "$($r.causa) $($r.abierto) $(@($ordenes | Where-Object { $_ -match ' usb$' }).Count)"
$q = & $base 'listo=true' ''; $q['tcpip 5555'] = { $script:equipos = @(); 'error: closed' }; $q['^connect'] = 'cannot connect: (10061)'; Preparar @(, $WIFI) $q; $r = Connect-Puente 'adb'; Es 'no vuelve y el 5555 rechaza: cerrado' 'perdido False' "$($r.causa) $($r.abierto)"
$q['^connect'] = 'failed: (10060)'; Preparar @(, $WIFI) $q; $r = Connect-Puente 'adb'; Es 'no vuelve y no contesta: no se da por cerrado' 'perdido True' "$($r.causa) $($r.abierto)"

Write-Host "$bien bien, $mal mal"; if ($mal) { exit 1 }
