# Arma el asistente en un solo .exe, con el compilador que trae Windows. No instala ni ejecuta nada en los equipos.
# Uso: armar.ps1 -Apks <carpeta con las dos APK y SHA256SUMS.txt> [-PlatformTools <carpeta>] [-Salida <archivo.exe>]
param([Parameter(Mandatory)][string]$Apks, [string]$PlatformTools = "$env:LOCALAPPDATA\Android\Sdk\platform-tools", [string]$Salida)
$ErrorActionPreference = 'Stop'
$telefono = @(Get-Item "$Apks\MultiAsistente-telefono-*.apk"); $reloj = @(Get-Item "$Apks\MultiAsistente-reloj-*.apk")
if ($telefono.Count -ne 1 -or $reloj.Count -ne 1) { throw 'Tiene que haber una APK de teléfono y una de reloj.' }
$version = $telefono[0].BaseName -replace '.*-'; if ($reloj[0].BaseName -replace '.*-' -ne $version) { throw 'Las dos APK deben ser de la misma versión.' }
$sumas = Get-Content "$Apks\SHA256SUMS.txt" -Raw
foreach ($a in $telefono + $reloj) { if ($sumas -notmatch ((Get-FileHash $a).Hash + '\s+\*?' + [regex]::Escape($a.Name))) { throw "La huella de $($a.Name) no coincide con SHA256SUMS.txt." } }
$adb = 'adb.exe', 'AdbWinApi.dll', 'AdbWinUsbApi.dll' | ForEach-Object { Get-Item "$PlatformTools\$_" }
foreach ($a in $adb) { $f = Get-AuthenticodeSignature $a; if ($f.Status -ne 'Valid' -or $f.SignerCertificate.Subject -notmatch 'O=Google LLC') { throw "$($a.Name) no lleva la firma de Google." } }
if (-not $Salida) { $Salida = Join-Path $Apks "Instalar-MultiAsistente-$version.exe" }

$tmp = Join-Path $env:TEMP "armar-$([guid]::NewGuid().ToString('N'))"; [void](New-Item -ItemType Directory $tmp)
try {
  Add-Type -AssemblyName System.Drawing
  $origen = [Drawing.Image]::FromFile("$PSScriptRoot\icono.png"); $lados = 16, 24, 32, 48, 256
  $datos = foreach ($l in $lados) {
    $b = New-Object Drawing.Bitmap $l, $l; $g = [Drawing.Graphics]::FromImage($b); $g.InterpolationMode = 'HighQualityBicubic'; $g.DrawImage($origen, 0, 0, $l, $l); $g.Dispose()
    $m = New-Object IO.MemoryStream; $b.Save($m, [Drawing.Imaging.ImageFormat]::Png); $b.Dispose(); , $m.ToArray()
  }
  $origen.Dispose(); $w = New-Object IO.BinaryWriter ([IO.File]::Create("$tmp\icono.ico"))
  $w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]$lados.Count); $pos = 6 + 16 * $lados.Count
  for ($i = 0; $i -lt $lados.Count; $i++) { $l = [byte]($lados[$i] % 256); $w.Write($l); $w.Write($l); $w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]32); $w.Write([uint32]$datos[$i].Length); $w.Write([uint32]$pos); $pos += $datos[$i].Length }
  foreach ($d in $datos) { $w.Write($d) }; $w.Close()
  Set-Content "$tmp\version.cs" "[assembly: System.Reflection.AssemblyVersion(`"$version.0`")]" -Encoding UTF8
  $dentro = $telefono + $reloj + $adb + (Get-Item "$PlatformTools\NOTICE.txt", "$PSScriptRoot\icono.png", "$PSScriptRoot\asistente.ps1", "$PSScriptRoot\equipos.ps1")
  $net = "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319"
  $con = @('/nologo', '/target:winexe', '/platform:anycpu', '/optimize+', '/codepage:65001', "/win32icon:$tmp\icono.ico", "/win32manifest:$PSScriptRoot\app.manifest", "/out:$Salida",
    "/reference:$([psobject].Assembly.Location)", "/reference:$net\WPF\PresentationFramework.dll", "/reference:$net\WPF\PresentationCore.dll", "/reference:$net\WPF\WindowsBase.dll", "/reference:$net\System.Xaml.dll") +
    ($dentro | ForEach-Object { "/resource:$($_.FullName),$($_.Name)" }) + @("$PSScriptRoot\Arrancador.cs", "$tmp\version.cs")
  & "$net\csc.exe" $con; if ($LASTEXITCODE) { throw "csc terminó con código $LASTEXITCODE" }
} finally { Remove-Item -LiteralPath $tmp -Recurse -Force }
"$Salida  $([math]::Round((Get-Item $Salida).Length / 1MB, 1)) MB  $((Get-FileHash $Salida).Hash.ToLower())"
