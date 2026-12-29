# Asistente de instalación de Multi Asistente: una ventana que lleva de la mano por cada paso.
# Lo abre el .exe que hace armar.ps1. Para desarrollarlo se puede abrir solo, con las dos APK y adb.exe en -Base.
# No pide permisos de administrador ni deja nada instalado en Windows. La clave de API nunca pasa por aquí: se escribe en el teléfono.
param([string]$Base = $PSScriptRoot, [string]$Lib = '', [switch]$SinMostrar)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName PresentationFramework, PresentationCore, WindowsBase
if (-not $Lib) { $Lib = [IO.File]::ReadAllText("$PSScriptRoot\equipos.ps1") }
. ([scriptblock]::Create($Lib))

if (-not $env:ANDROID_ADB_SERVER_PORT) { $env:ANDROID_ADB_SERVER_PORT = '5047' }
$e = @{ ingles = (Get-UICulture).TwoLetterISOLanguageName -ne 'es'; completo = $true; cable = $false; adb = "$Base\adb.exe"; adbListo = $false
  telefono = $null; reloj = $null; codigos = @(); paso = 0; hechos = @{}; ocupado = $false; vinculando = $false }
$apk = @{}
foreach ($cual in 'telefono', 'reloj') { $apk[$cual] = Get-ChildItem -Path "$Base\MultiAsistente-$cual-*.apk" -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName }
function L([string]$es, [string]$en) { if ($e.ingles) { $en } else { $es } }

# ---------- Trabajo en segundo plano: la ventana nunca se queda congelada ----------
$fondo = [RunspaceFactory]::CreateRunspacePool(1, 3); $fondo.Open()
$tareas = New-Object Collections.ArrayList
function Start-Tarea([string]$funcion, [object[]]$con, [scriptblock]$al, [bool]$vigila = $false) {
  $ps = [PowerShell]::Create(); $ps.RunspacePool = $fondo
  [void]$ps.AddScript({ param($lib, $f, $a) . ([scriptblock]::Create($lib)); & $f @a }).AddArgument($Lib).AddArgument($funcion).AddArgument($con)
  [void]$tareas.Add(@{ ps = $ps; espera = $ps.BeginInvoke(); al = $al; vigila = $vigila; paso = $e.paso })
}
function Receive-Tareas {
  foreach ($t in @($tareas | Where-Object { $_.espera.IsCompleted })) {
    $tareas.Remove($t)
    $r = try { @($t.ps.EndInvoke($t.espera))[-1] } catch { @{ ok = $false; causa = 'otro'; detalle = "$($_.Exception.Message)" } } finally { $t.ps.Dispose() }
    # Lo que se estaba mirando para un paso ya cerrado no interesa.
    if ($t.siempre -or $t.paso -eq $e.paso) { & $t.al $r }
  }
}

# ---------- Piezas de la ventana ----------
[xml]$xaml = @'
<Window xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation" xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml"
  Title="Multi Asistente" Width="1120" Height="760" MinWidth="900" MinHeight="560" WindowStartupLocation="CenterScreen"
  Background="#05080D" Foreground="#EEF3F7" FontFamily="Segoe UI" FontSize="16" UseLayoutRounding="True">
  <Window.Resources>
    <Style x:Key="Lleno" TargetType="Button">
      <Setter Property="Background" Value="#91F4DC"/><Setter Property="Foreground" Value="#04221C"/><Setter Property="FontWeight" Value="SemiBold"/>
      <Setter Property="Padding" Value="24,11"/><Setter Property="Cursor" Value="Hand"/><Setter Property="BorderThickness" Value="2"/><Setter Property="BorderBrush" Value="#91F4DC"/>
      <Setter Property="FocusVisualStyle" Value="{x:Null}"/>
      <Setter Property="Template"><Setter.Value><ControlTemplate TargetType="Button">
        <Border x:Name="b" Background="{TemplateBinding Background}" BorderBrush="{TemplateBinding BorderBrush}" BorderThickness="{TemplateBinding BorderThickness}" CornerRadius="22" Padding="{TemplateBinding Padding}">
          <ContentPresenter HorizontalAlignment="Center" VerticalAlignment="Center"/></Border>
        <ControlTemplate.Triggers>
          <Trigger Property="IsMouseOver" Value="True"><Setter TargetName="b" Property="Opacity" Value=".88"/></Trigger>
          <Trigger Property="IsKeyboardFocused" Value="True"><Setter TargetName="b" Property="BorderBrush" Value="#FFFFFF"/></Trigger>
          <Trigger Property="IsEnabled" Value="False"><Setter TargetName="b" Property="Opacity" Value=".35"/></Trigger>
        </ControlTemplate.Triggers></ControlTemplate></Setter.Value></Setter>
    </Style>
    <Style x:Key="Suave" TargetType="Button" BasedOn="{StaticResource Lleno}">
      <Setter Property="Background" Value="#1F2932"/><Setter Property="Foreground" Value="#EEF3F7"/><Setter Property="BorderBrush" Value="#52616E"/><Setter Property="FontWeight" Value="Normal"/>
    </Style>
  </Window.Resources>
  <Grid>
    <Grid.ColumnDefinitions><ColumnDefinition Width="262"/><ColumnDefinition/></Grid.ColumnDefinitions>
    <Border Background="#0B1016" Padding="24,28">
      <DockPanel><StackPanel DockPanel.Dock="Top" Orientation="Horizontal" Margin="0,0,0,26">
        <Image x:Name="Icono" Width="44" Height="44" Margin="0,0,12,0"/><TextBlock x:Name="Marca" FontSize="19" FontWeight="SemiBold" VerticalAlignment="Center"/></StackPanel>
        <StackPanel x:Name="Indice"/></DockPanel>
    </Border>
    <Grid Grid.Column="1"><Grid.RowDefinitions><RowDefinition/><RowDefinition Height="Auto"/></Grid.RowDefinitions>
      <ScrollViewer x:Name="Rollo" VerticalScrollBarVisibility="Auto" Focusable="False"><Grid Margin="40,34,34,20">
        <Grid.ColumnDefinitions><ColumnDefinition MaxWidth="620"/><ColumnDefinition Width="Auto"/></Grid.ColumnDefinitions>
        <StackPanel x:Name="Hoja"/><StackPanel x:Name="Dibujos" Grid.Column="1" Margin="34,56,0,0"/></Grid></ScrollViewer>
      <Border Grid.Row="1" Padding="40,16" BorderBrush="#1F2932" BorderThickness="0,1,0,0"><DockPanel x:Name="Pie" LastChildFill="False"/></Border>
    </Grid>
  </Grid>
</Window>
'@
$ventana = [Windows.Markup.XamlReader]::Load((New-Object Xml.XmlNodeReader $xaml))
$ventana.Height = [Math]::Min(820, [Windows.SystemParameters]::WorkArea.Height); $ventana.Width = [Math]::Min(1120, [Windows.SystemParameters]::WorkArea.Width)
$hoja, $pie, $indice, $marca, $rollo, $dibujos = 'Hoja', 'Pie', 'Indice', 'Marca', 'Rollo', 'Dibujos' | ForEach-Object { $ventana.FindName($_) }
if (Test-Path "$Base\icono.png") { $img = New-Object Windows.Media.Imaging.BitmapImage; $img.BeginInit(); $img.CacheOption = 'OnLoad'; $img.UriSource = [Uri]"$Base\icono.png"; $img.EndInit(); $ventana.FindName('Icono').Source = $img; $ventana.Icon = $img }
function Get-Color([string]$c) { [Windows.Media.BrushConverter]::new().ConvertFromString($c) }

# **así** va en negrita.
function Set-Texto($bloque, [string]$texto) {
  $bloque.Inlines.Clear(); $n = 0
  foreach ($trozo in $texto -split '\*\*') { $r = New-Object Windows.Documents.Run $trozo; if ($n++ % 2) { $r.FontWeight = 'SemiBold'; $r.Foreground = Get-Color '#FFFFFF' }; $bloque.Inlines.Add($r) }
}
function New-Texto([string]$texto, [double]$letra = 16, [string]$color = '#CFD9E2') {
  $t = New-Object Windows.Controls.TextBlock; $t.TextWrapping = 'Wrap'; $t.FontSize = $letra; $t.LineHeight = $letra * 1.45; $t.Foreground = Get-Color $color; Set-Texto $t $texto; $t
}
function Add-Parrafo([string]$texto, [string]$color = '#CFD9E2') { $t = New-Texto $texto 16 $color; $t.Margin = '0,0,0,14'; [void]$hoja.Children.Add($t) }
function Add-Grupo([string]$texto) { $t = New-Texto $texto 17 '#91F4DC'; $t.FontWeight = 'SemiBold'; $t.Margin = '0,8,0,8'; [void]$hoja.Children.Add($t) }
function Add-Pasos([string[]]$pasos, [bool]$orden = $true) {
  $n = 0
  foreach ($p in $pasos) {
    $n++; $g = New-Object Windows.Controls.DockPanel; $g.Margin = '0,0,0,9'
    $num = New-Texto $(if ($orden) { "$n." } else { [string][char]0x2022 }) 16 '#91F4DC'; $num.Width = 28; [void]$g.Children.Add($num); [void]$g.Children.Add((New-Texto $p)); [void]$hoja.Children.Add($g)
  }
}
function Add-Enlace([string]$texto, [string]$url) {
  $t = New-Object Windows.Controls.TextBlock; $t.Margin = '0,0,0,14'; $h = New-Object Windows.Documents.Hyperlink (New-Object Windows.Documents.Run $texto)
  $h.Foreground = Get-Color '#91F4DC'; $h.NavigateUri = $url; $h.Add_RequestNavigate({ Start-Process $_.Uri.AbsoluteUri }); $t.Inlines.Add($h); [void]$hoja.Children.Add($t)
}
# El recuadro que dice qué está pasando ahora.
function Add-Aviso {
  $b = New-Object Windows.Controls.Border; $b.CornerRadius = 14; $b.Padding = '18,14'; $b.Margin = '0,10,0,16'; $b.BorderThickness = 1; $b.Child = New-Texto ''
  [Windows.Automation.AutomationProperties]::SetLiveSetting($b.Child, 'Polite')
  [void]$hoja.Children.Add($b); $script:aviso = $b
}
function Set-Aviso([string]$texto, [string]$tipo = 'espera') {
  $fondoAviso, $borde = switch ($tipo) { 'bien' { '#0B2A23', '#91F4DC' } 'mal' { '#2B0F0B', '#FF9A8A' } default { '#121920', '#52616E' } }
  $aviso.Background = Get-Color $fondoAviso; $aviso.BorderBrush = Get-Color $borde; $aviso.Visibility = if ($texto) { 'Visible' } else { 'Collapsed' }
  if ($aviso.Child.Tag -ne $texto) { $aviso.Child.Tag = $texto; Set-Texto $aviso.Child $texto }
}
# Un teléfono o un reloj de mentira con lo que hay que tocar resaltado. Fila: '>' = es esta; '|si' = interruptor encendido.
function Add-Dibujo([string]$equipo, [string]$titulo, [string[]]$filas, [string]$codigo = '') {
  $r = $equipo -eq 'reloj'; $m = New-Object Windows.Controls.Border; $m.BorderBrush = Get-Color '#52616E'; $m.Background = Get-Color '#000000'; $m.Margin = '0,0,0,18'
  $m.Width = 232; if ($r) { $m.Height = 232; $m.CornerRadius = 116; $m.BorderThickness = 7; $m.Padding = '20,18' } else { $m.CornerRadius = 24; $m.BorderThickness = 5; $m.Padding = '12,16' }
  $s = New-Object Windows.Controls.StackPanel; $s.VerticalAlignment = 'Center'; $m.Child = $s
  $t = New-Texto $titulo 12.5 '#93A1AE'; $t.TextAlignment = if ($r) { 'Center' } else { 'Left' }; $t.Margin = '6,0,6,8'; [void]$s.Children.Add($t)
  if ($codigo) {
    $c = New-Texto $codigo 25 '#91F4DC'; $c.FontWeight = 'SemiBold'; $c.TextAlignment = 'Center'; [void]$s.Children.Add($c)
  }
  foreach ($f in $filas) {
    $texto, $si = ($f -replace '^>') -split '\|'; $es = $f[0] -eq '>'
    $b = New-Object Windows.Controls.Border; $b.CornerRadius = 11; $b.Padding = '10,7'; $b.Margin = '0,0,0,6'; $b.BorderThickness = 2
    $b.Background = Get-Color '#1F2932'; $b.BorderBrush = Get-Color $(if ($es) { '#91F4DC' } else { '#1F2932' }); $d = New-Object Windows.Controls.DockPanel
    if ($si) {
      $p = New-Object Windows.Controls.Border; $p.Width = 26; $p.Height = 15; $p.CornerRadius = 7.5; $p.Background = Get-Color '#91F4DC'; $p.VerticalAlignment = 'Center'; $p.Margin = '6,0,0,0'
      $o = New-Object Windows.Shapes.Ellipse; $o.Width = 11; $o.Height = 11; $o.Fill = Get-Color '#04221C'; $o.HorizontalAlignment = 'Right'; $o.Margin = '0,0,2,0'; $p.Child = $o
      [Windows.Controls.DockPanel]::SetDock($p, 'Right'); [void]$d.Children.Add($p)
    }
    $x = New-Texto $texto 12.5 $(if ($es) { '#FFFFFF' } else { '#93A1AE' }); $x.LineHeight = 16; $x.VerticalAlignment = 'Center'; if ($r) { $x.TextAlignment = 'Center' }; [void]$d.Children.Add($x); $b.Child = $d; [void]$s.Children.Add($b)
  }
  [void]$dibujos.Children.Add($m)
}
function New-Boton([string]$texto, [scriptblock]$al, [string]$estilo = 'Lleno') {
  $b = New-Object Windows.Controls.Button; $b.Style = $ventana.FindResource($estilo); $b.Content = $texto; $b.Add_Click($al); $b
}
function Add-Campo([string]$rotulo, [string]$ejemplo, [double]$ancho = 300) {
  $r = New-Texto $rotulo 15 '#EEF3F7'; $r.Margin = '0,4,0,5'; [void]$hoja.Children.Add($r)
  $c = New-Object Windows.Controls.TextBox; $c.Width = $ancho; $c.HorizontalAlignment = 'Left'; $c.FontSize = 19; $c.Padding = '10,7'; $c.Margin = '0,0,0,4'
  $c.Background = Get-Color '#121920'; $c.Foreground = Get-Color '#FFFFFF'; $c.BorderBrush = Get-Color '#52616E'; $c.CaretBrush = Get-Color '#91F4DC'
  [Windows.Automation.AutomationProperties]::SetName($c, $rotulo)
  [void]$hoja.Children.Add($c); if ($ejemplo) { $n = New-Texto $ejemplo 14 '#93A1AE'; $n.Margin = '0,0,0,10'; [void]$hoja.Children.Add($n) }; $c
}
function Set-Pie([object]$seguir, [object[]]$otros = @()) {
  $pie.Children.Clear()
  if ($e.paso -gt 0 -and $PASOS[$e.paso].id -ne 'fin') { $a = New-Boton (L 'Atrás' 'Back') { Show-Paso ($e.paso - 1) } 'Suave'; $a.IsEnabled = -not $e.ocupado; [void]$pie.Children.Add($a) }
  foreach ($b in @($seguir) + $otros | Where-Object { $_ }) { [Windows.Controls.DockPanel]::SetDock($b, 'Right'); $b.Margin = '12,0,0,0'; [void]$pie.Children.Add($b) }
  if ($seguir) { $seguir.IsDefault = $true }; $script:seguir = $seguir
}
# Mientras algo trabaja no se puede tocar nada más.
function Set-Ocupado([bool]$si) { $e.ocupado = $si; $pie.IsEnabled = -not $si; $hoja.IsEnabled = -not $si }
function Complete-Paso([string]$como = 'hecho') { $e.hechos[$PASOS[$e.paso].id] = $como; Show-Paso ($e.paso + 1) }

# ---------- Los pasos ----------
$NOMBRES = @{ telefono = @('el teléfono', 'the phone'); reloj = @('el reloj', 'the watch') }
function Get-Nombre([string]$cual) { L $NOMBRES[$cual][0] $NOMBRES[$cual][1] }
$TROPIEZOS = @{
  nueva = @('Ya tiene una versión más nueva que esta. Descarga el instalador más reciente.', 'It already has a newer version than this one. Download the latest installer.')
  espacio = @('No queda espacio. Libera un poco y vuelve a intentarlo.', 'There is no space left. Free some up and try again.')
  bloqueado = @('El equipo rechazó la instalación. Mira si muestra un aviso y acéptalo. En un Samsung, apaga el **Bloqueador automático**; en un Xiaomi, enciende **Instalar vía USB**.',
    'The device refused the installation. Check whether it shows a prompt and accept it. On a Samsung, turn off **Auto Blocker**; on a Xiaomi, turn on **Install via USB**.')
  otro = @('No se pudo instalar. Comprueba que sigue conectado y con la pantalla encendida, y vuelve a intentarlo.', 'It could not be installed. Check that it is still connected with its screen on, and try again.')
}
function Start-Instalacion([string]$cual) {
  Set-Ocupado $true; $script:instalando = $cual
  Set-Aviso (L "Instalando en $(Get-Nombre $cual). En el reloj puede tardar un par de minutos." "Installing on $(Get-Nombre $cual). On the watch it can take a couple of minutes.")
  Start-Tarea 'Install-Apk' @($e.adb, $e[$cual].serie, $apk[$cual]) {
    param($r) Set-Ocupado $false
    if ($r.ok) { Complete-Paso; return }
    if ($r.causa -eq 'firma') {
      $script:conflicto = $true
      Set-Aviso (L "En $(Get-Nombre $instalando) ya hay una versión de la app con otra firma, y Android no deja ponerle esta encima. Hay que quitarla antes: **se borran sus ajustes, su clave de API y su vinculación.**" `
          "$(Get-Mayuscula (Get-Nombre $instalando)) already has a version of the app with a different signature, and Android will not install this one over it. It has to be removed first: **its settings, API key and pairing are erased.**") 'mal'
      Set-Pie (New-Boton (L 'Borrar la anterior e instalar' 'Erase the old one and install') {
          Set-Ocupado $true; Set-Aviso (L 'Quitando la versión anterior…' 'Removing the old version…')
          Start-Tarea 'Uninstall-App' @($e.adb, $e[$instalando].serie) { param($r) Set-Ocupado $false; $script:conflicto = $false
            if ($r.ok) { Start-Instalacion $instalando } else { Set-Aviso (L 'No se pudo quitar. Desinstálala a mano en el equipo y vuelve a este paso.' 'It could not be removed. Uninstall it on the device and come back to this step.') 'mal' } }
        }); return
    }
    $d = if ($TROPIEZOS[$r.causa]) { $r.causa } else { 'otro' }
    $script:tropiezo = (L $TROPIEZOS[$d][0] $TROPIEZOS[$d][1]) + $(if ($r.detalle) { " ($($r.detalle))" }); Set-Aviso $tropiezo 'mal'
  }
}

# ---------- Vincular con el código de seis números ----------
function Add-Codigo([string]$cual) {
  $script:noticia = $null; $script:codigosViejos = ''
  $script:cCod = Add-Campo (L 'Código de seis números' 'Six-digit code') '' 170
  # Casi nunca hace falta: el asistente encuentra la dirección solo.
  $script:mano = New-Object Windows.Controls.StackPanel; $mano.Visibility = 'Collapsed'; $antes = $hoja.Children.Count
  $script:cDir = Add-Campo (L 'Dirección que sale junto al código' 'Address shown with the code') (L 'Por ejemplo 192.168.1.20:41234, con los dos puntos' 'For example 192.168.1.20:41234, with the colon')
  $script:otra = New-Object Windows.Controls.StackPanel; $otra.Visibility = 'Collapsed'; $medio = $hoja.Children.Count
  $script:cPuerto = Add-Campo (L 'La otra dirección' 'The other address') (L 'La de la pantalla principal de Depuración inalámbrica; termina en un número distinto' 'The one on the main Wireless debugging screen; it ends in a different number')
  $todos = @($hoja.Children); for ($i = $antes; $i -lt $todos.Count; $i++) { $hoja.Children.Remove($todos[$i]); [void]$(if ($i -lt $medio) { $mano } else { $otra }).Children.Add($todos[$i]) }
  [void]$hoja.Children.Add($mano); [void]$hoja.Children.Add($otra); [void]$cCod.Focus()
}
# Lo que se ve mientras no hay equipo. $noticia es el resultado del último intento: no se tapa hasta que se abre otra pantalla de código.
function Update-Codigo([string]$cual) {
  if ($noticia -and $noticia -ne 'puerto' -and $e.codigos -and "$($e.codigos)" -ne $codigosViejos) { $script:noticia = $null }
  if ($noticia) { return }
  $n = @($e.codigos).Count
  if ($n) { $mano.Visibility = 'Collapsed'; Set-Aviso (L "Veo la pantalla del código en $(Get-Nombre $cual). Escribe los seis números y toca **Vincular**." "I can see the code screen on $(Get-Nombre $cual). Type the six digits and click **Pair**.") 'bien' }
  elseif (((Get-Date) - $desde).TotalSeconds -gt 90) {
    $mano.Visibility = 'Visible'
    Set-Aviso (L 'No encuentro la pantalla del código. Comprueba que los dos están en la **misma Wi-Fi** y sin VPN. Si Windows pregunta por **adb.exe**, permítelo en redes privadas. También puedes copiar arriba la **dirección** que sale junto al código.' `
        'I cannot find the code screen. Check that both are on the **same Wi-Fi** with no VPN. If Windows asks about **adb.exe**, allow it on private networks. You can also copy the **address** shown with the code into the box above.')
  } else { Set-Aviso (L 'Esperando a que abras la pantalla del código…' 'Waiting for you to open the code screen…') }
}
function Start-Vincular([string]$cual) {
  $script:vincula = $cual; $script:codigosViejos = "$($e.codigos)"
  $al = { param($r) Set-Ocupado $false; $n = Get-Nombre $vincula
    if ($r.ok) { $script:noticia = 'ok'; Set-Aviso (L 'Vinculado. Un momento…' 'Paired. One moment…') 'bien'; return }
    $script:noticia = $r.causa; $cCod.Text = ''
    switch ($r.causa) {
      'puerto' { $otra.Visibility = 'Visible'; Set-Aviso (L "$(Get-Mayuscula $n) aceptó el código. **Falta un dato:** vuelve atrás una pantalla, copia arriba la dirección que sale ahí y toca otra vez **Vincular**." "$(Get-Mayuscula $n) accepted the code. **One more thing:** go back one screen, copy the address shown there into the box above and click **Pair** again.") }
      'codigo' { Set-Aviso (L 'No aceptó ese código. Cierra la ventana del código, ábrela otra vez y escribe el **nuevo**: cambia cada vez.' 'It did not accept that code. Close the code window, open it again and type the **new** one: it changes every time.') 'mal' }
      'otroequipo' { Set-Aviso (L "Ese código era del otro equipo, que ya quedó vinculado. Ahora abre la pantalla del código en **$n**." "That code was from the other device, which is now paired. Now open the code screen on **$n**.") 'mal' }
      default { $mano.Visibility = 'Visible'; Set-Aviso (L "No alcanzo $n. Comprueba que está en la misma Wi-Fi que esta computadora, con la pantalla encendida y sin VPN, y abre otra vez la pantalla del código. Las redes de hoteles, escuelas u oficinas suelen impedirlo." "I cannot reach $n. Check that it is on the same Wi-Fi as this computer, with its screen on and no VPN, and open the code screen again. Hotel, school and office networks often block this.") 'mal' }
    }
  }
  if ($otra.Visibility -eq 'Visible' -and $cPuerto.Text) {
    $d = ConvertTo-Direccion $cPuerto.Text
    if (-not $d) { $script:noticia = 'dir'; Set-Aviso (L 'La dirección debe parecerse a **192.168.1.20:41234**.' 'The address should look like **192.168.1.20:41234**.') 'mal'; return }
    Set-Ocupado $true; Set-Aviso (L 'Conectando…' 'Connecting…'); Start-Tarea 'Connect-Puerto' @($e.adb, $cual, $d) $al; return
  }
  $c = $cCod.Text -replace '\D'
  if ($c.Length -ne 6) { $script:noticia = 'seis'; Set-Aviso (L 'El código tiene **seis números**.' 'The code has **six digits**.') 'mal'; return }
  $d = if ($mano.Visibility -eq 'Visible' -and $cDir.Text) { ConvertTo-Direccion $cDir.Text } else { @($e.codigos)[-1] }
  if (-not $d) {
    $mano.Visibility = 'Visible'; $script:noticia = 'dir'
    Set-Aviso (L 'No encuentro esa pantalla en la red. Déjala abierta y copia arriba también la **dirección** que sale junto al código, parecida a **192.168.1.20:41234**.' 'I cannot find that screen on the network. Leave it open and also copy the **address** shown with the code, similar to **192.168.1.20:41234**, into the box above.') 'mal'; return
  }
  Set-Ocupado $true; Set-Aviso (L 'Vinculando…' 'Pairing…'); Start-Tarea 'Connect-Codigo' @($e.adb, $cual, $d, $c) $al
}
function Get-Mayuscula([string]$t) { $t.Substring(0, 1).ToUpper() + $t.Substring(1) }

$PASOS = @(
  @{ id = 'inicio'; titulo = @('Bienvenida', 'Welcome'); pinta = {
      Add-Parrafo (L 'Este asistente instala la app en tu teléfono y en tu reloj y te dice qué tocar en cada momento. No hace falta saber de computadoras.' 'This assistant installs the app on your phone and watch and tells you what to tap at each point. You do not need to know about computers.')
      Add-Grupo (L 'Ten a mano' 'Have ready')
      Add-Pasos @((L 'Tu **teléfono Android** (11 o posterior) y tu **reloj Wear OS**, ya emparejados entre sí y con batería.' 'Your **Android phone** (11 or later) and your **Wear OS watch**, already paired with each other and charged.'),
        (L 'Los dos en **la misma Wi-Fi que esta computadora**. Mejor la de casa: las de hoteles, escuelas u oficinas suelen impedir que los equipos se vean.' 'Both on **the same Wi-Fi as this computer**. Your home one is best: hotels, schools and offices often keep devices from seeing each other.'),
        (L 'Unos **quince minutos**. No necesitas cables ni descargar nada más.' 'About **fifteen minutes**. You do not need cables or any other download.')) $false
      Add-Grupo (L '¿Qué quieres usar?' 'What do you want to use?')
      foreach ($o in @(@($true, (L 'Todo: Gemini, Duet y Privado' 'Everything: Gemini, Duet and Private'), (L 'Android 14 o posterior. Hay que vincular un «puente»; te lo explico al llegar.' 'Android 14 or later. It needs a “bridge” to be paired; I explain it when we get there.')),
          @($false, (L 'Solo Privado' 'Private only'), (L 'Un asistente que usa tu propia clave de Gemini. Más sencillo y sin permisos especiales.' 'An assistant that uses your own Gemini key. Simpler, with no special permissions.')))) {
        $r = New-Object Windows.Controls.RadioButton; $r.GroupName = 'que'; $r.Tag = $o[0]; $r.IsChecked = $e.completo -eq $o[0]; $r.Margin = '0,0,0,10'; $r.VerticalContentAlignment = 'Top'
        $s = New-Object Windows.Controls.StackPanel; $s.Margin = '8,-4,0,0'; [void]$s.Children.Add((New-Texto "**$($o[1])**")); [void]$s.Children.Add((New-Texto $o[2] 14 '#93A1AE')); $r.Content = $s
        [Windows.Automation.AutomationProperties]::SetName($r, $o[1]); $r.Add_Checked({ $e.completo = $this.Tag; Update-Indice }); [void]$hoja.Children.Add($r)
      }
      Add-Parrafo (L 'Trae dentro las dos apps y **ADB**, la herramienta de Google para hablar con equipos Android. Si Windows pregunta por **adb.exe**, permítelo en redes privadas. Al cerrar no deja nada instalado.' 'It includes both apps and **ADB**, Google''s tool for talking to Android devices. If Windows asks about **adb.exe**, allow it on private networks. Nothing stays installed when you close it.') '#93A1AE'
      Set-Pie (New-Boton (L 'Empezar' 'Start') { Complete-Paso }) @((New-Boton (L 'English' 'Español') { $e.ingles = -not $e.ingles; Show-Paso 0 } 'Suave'))
    } }
  @{ id = 'telefono'; titulo = @('Tu teléfono', 'Your phone'); pinta = {
      Add-Pasos @(@(
        if (-not $e.cable) { L 'Conecta el teléfono a la **misma Wi-Fi** que esta computadora.' 'Connect the phone to the **same Wi-Fi** as this computer.' }
        (L 'Abre **Ajustes › Acerca del teléfono**. En un Samsung entra además en **Información de software**.' 'Open **Settings › About phone**. On a Samsung, also go into **Software information**.')
        (L 'Toca **siete veces** seguidas **Número de compilación**. Pide tu PIN y dice que ya eres desarrollador.' 'Tap **Build number** **seven times** in a row. It asks for your PIN and says you are now a developer.')
        if ($e.cable) {
            (L 'Vuelve a Ajustes, baja hasta **Opciones de desarrollador** (en algunos está dentro de **Sistema**) y enciende **Depuración por USB**.' 'Go back to Settings, scroll to **Developer options** (on some phones it is inside **System**) and turn on **USB debugging**.')
            (L 'Conecta el cable a esta computadora y deja el teléfono **desbloqueado**.' 'Plug the cable into this computer and keep the phone **unlocked**.')
            (L 'Saldrá **«¿Permitir depuración por USB?»**. Marca **Permitir siempre** y acepta.' 'It will ask **“Allow USB debugging?”**. Check **Always allow** and accept.')
          } else {
            (L 'Vuelve a Ajustes, baja hasta **Opciones de desarrollador** (en algunos está dentro de **Sistema**) y enciende **Depuración por USB** y **Depuración inalámbrica**. Las dos, aunque no uses cable.' 'Go back to Settings, scroll to **Developer options** (on some phones it is inside **System**) and turn on **USB debugging** and **Wireless debugging**. Both, even without a cable.')
            (L 'Toca el **texto** «Depuración inalámbrica», no el interruptor, y luego **Vincular dispositivo con un código de vinculación**.' 'Tap the **words** “Wireless debugging”, not the switch, and then **Pair device with pairing code**.')
            (L 'Saldrá un código de seis números. **No cierres esa ventana** y escríbelo aquí:' 'A six-digit code appears. **Do not close that window** and type it here:')
          }))
      if (-not $e.cable) { Add-Codigo 'telefono' }
      Add-Aviso
      Add-Parrafo (L '¿No te deja encenderla? En un Samsung, apaga antes **Ajustes › Seguridad y privacidad › Bloqueador automático**.' 'It will not let you turn it on? On a Samsung, first turn off **Settings › Security and privacy › Auto Blocker**.') '#93A1AE'
      if ($e.cable) { Add-Dibujo 'telefono' (L 'Opciones de desarrollador' 'Developer options') @((L '>Depuración por USB|si' '>USB debugging|si')) }
      else {
        Add-Dibujo 'telefono' (L 'Opciones de desarrollador' 'Developer options') @((L 'Depuración por USB|si' 'USB debugging|si'), (L '>Depuración inalámbrica|si' '>Wireless debugging|si'))
        Add-Dibujo 'telefono' (L 'Código de vinculación de Wi-Fi' 'Wi-Fi pairing code') @() '482 915'
      }
      $script:cambio = New-Boton $(if ($e.cable) { L 'Hacerlo sin cable' 'Do it without a cable' } else { L 'Prefiero usar el cable' 'I would rather use the cable' }) { $e.cable = -not $e.cable; Show-Paso $e.paso } 'Suave'
      $al = { if ($e.telefono) { Start-Instalacion 'telefono' } else { Start-Vincular 'telefono' } }
      Set-Pie (New-Boton (L 'Vincular' 'Pair') $al) @($cambio); if ($e.cable) { $seguir.Content = L 'Instalar en el teléfono' 'Install on the phone'; $seguir.IsEnabled = $false }
    }; vigila = {
      param($r) if ($conflicto -or $tropiezo) { if ($r.telefono) { return } }
      $antes = $e.telefono; $e.telefono = $r.telefono; $t = $r.telefono; $e.codigos = $r.codigos
      if (-not $t) {
        if (-not $e.cable) { if ($antes) { $seguir.Content = L 'Vincular' 'Pair'; $seguir.IsEnabled = $true; $script:noticia = $null }; Update-Codigo 'telefono'; return }
        $seguir.IsEnabled = $false
        if ($r.sinPermiso) { Set-Aviso (L '**Mira el teléfono:** marca **Permitir siempre** y toca **Permitir**. Si no ves el aviso, desconecta y vuelve a conectar el cable.' '**Look at the phone:** check **Always allow** and tap **Allow**. If you do not see the prompt, unplug the cable and plug it back in.') }
        elseif ($r.sinRespuesta) { Set-Aviso (L 'El teléfono no contesta. Desconecta el cable, espera unos segundos y conéctalo otra vez.' 'The phone does not answer. Unplug the cable, wait a few seconds and plug it back in.') }
        elseif ($r.otroAdb) { Set-Aviso (L 'No veo el teléfono, y otro programa está usando ADB (por ejemplo Android Studio). Ciérralo, o toca **Hacerlo sin cable**.' 'I cannot see the phone, and another program is using ADB (for example Android Studio). Close it, or click **Do it without a cable**.') }
        elseif (((Get-Date) - $desde).TotalSeconds -gt 40) { Set-Aviso (L 'Sigo sin verlo. Prueba **otro cable** (muchos solo cargan) u otro puerto. Lo más fácil suele ser tocar **Hacerlo sin cable**.' 'I still cannot see it. Try **another cable** (many only charge) or another port. The easiest is usually to click **Do it without a cable**.') }
        else { Set-Aviso (L 'Esperando el teléfono…' 'Waiting for the phone…') }
        return
      }
      $seguir.Content = L 'Instalar en el teléfono' 'Install on the phone'; $vale = $false
      if ($r.telefonos -gt 1) { Set-Aviso (L 'Hay varios teléfonos conectados. Deja solo el tuyo.' 'Several phones are connected. Leave only yours.') 'mal' }
      elseif ($t.api -lt 30) { Set-Aviso (L "Tu $($t.nombre) tiene Android $($t.android), y la app necesita Android 11 o posterior." "Your $($t.nombre) has Android $($t.android), and the app needs Android 11 or later.") 'mal' }
      elseif ($e.completo -and $t.api -lt 34) { Set-Aviso (L "Tu $($t.nombre) tiene Android $($t.android). El puente con Gemini y Duet necesita Android 14. Vuelve al principio y elige **Solo Privado**." "Your $($t.nombre) has Android $($t.android). The bridge to Gemini and Duet needs Android 14. Go back to the start and choose **Private only**.") 'mal' }
      elseif ($e.completo -and -not $t.usb) { Set-Aviso (L 'Ya veo tu teléfono, pero falta encender también **Depuración por USB**. Está en la misma lista, un poco más arriba.' 'I can see your phone, but **USB debugging** must be on too. It is in the same list, a little higher.') }
      else { $vale = $true; Set-Aviso (L "Encontrado: **$($t.nombre)**, Android $($t.android)." "Found: **$($t.nombre)**, Android $($t.android).") 'bien' }
      $seguir.IsEnabled = $vale
    } }
  @{ id = 'reloj'; titulo = @('Tu reloj', 'Your watch'); pinta = {
      Add-Pasos @((L 'En el reloj, conecta la **Wi-Fi** a la misma red que esta computadora. Déjalo **en el cargador**: así no se duerme.' 'On the watch, connect **Wi-Fi** to the same network as this computer. Leave it **on its charger** so it does not fall asleep.'),
        (L 'Abre **Ajustes › Sistema › Acerca de › Versiones** y toca **siete veces** **Número de compilación**. El camino cambia un poco según el reloj.' 'Open **Settings › System › About › Versions** and tap **Build number** **seven times**. The path varies a little between watches.'),
        (L 'Vuelve a Ajustes, entra en **Opciones de desarrollador** y enciende **Depuración ADB** y después **Depuración inalámbrica**. Si pregunta, acepta.' 'Go back to Settings, open **Developer options** and turn on **ADB debugging** and then **Wireless debugging**. If it asks, accept.'),
        (L 'Dentro de Depuración inalámbrica toca **Vincular dispositivo nuevo**. **Deja el código a la vista** y escríbelo aquí:' 'Inside Wireless debugging tap **Pair new device**. **Keep the code on screen** and type it here:'))
      Add-Codigo 'reloj'; Add-Aviso
      Add-Dibujo 'reloj' (L 'Depuración inalámbrica' 'Wireless debugging') @((L 'Activada|si' 'On|si'), (L '>Vincular dispositivo nuevo' '>Pair new device'))
      Add-Dibujo 'reloj' (L 'Código de Wi-Fi' 'Wi-Fi pairing code') @() '730 264'
      Set-Pie (New-Boton (L 'Vincular' 'Pair') { if ($e.reloj) { Start-Instalacion 'reloj' } else { Start-Vincular 'reloj' } }) @((New-Boton (L 'Lo haré después' 'I will do it later') { Complete-Paso 'omitido' } 'Suave'))
    }; vigila = {
      param($r) if ($conflicto -or $tropiezo) { if ($r.reloj) { return } }
      $antes = $e.reloj; $e.reloj = $r.reloj; $w = $r.reloj; $e.codigos = $r.codigos; if ($r.telefono) { $e.telefono = $r.telefono }
      if (-not $w) { if ($antes) { $seguir.Content = L 'Vincular' 'Pair'; $seguir.IsEnabled = $true; $script:noticia = $null }; Update-Codigo 'reloj'; return }
      $seguir.Content = L 'Instalar en el reloj' 'Install on the watch'; $vale = $false
      if ($r.relojes -gt 1) { Set-Aviso (L 'Hay varios relojes conectados. Deja solo el tuyo.' 'Several watches are connected. Leave only yours.') 'mal' }
      elseif ($w.api -lt 30) { Set-Aviso (L "Tu $($w.nombre) es demasiado antiguo: hace falta Wear OS 3 o posterior." "Your $($w.nombre) is too old: Wear OS 3 or later is needed.") 'mal' }
      else { $vale = $true; Set-Aviso (L "Encontrado: **$($w.nombre)**. Deja su pantalla encendida mientras se instala." "Found: **$($w.nombre)**. Keep its screen on while it installs.") 'bien' }
      $seguir.IsEnabled = $vale
    } }
  @{ id = 'permisos'; titulo = @('Permiso de micrófono', 'Microphone permission'); pinta = {
      Add-Parrafo $(if ($e.hechos['reloj'] -eq 'hecho') { L 'Las dos apps ya están instaladas. Ahora el reloj necesita permiso para oírte.' 'Both apps are installed. Now the watch needs permission to hear you.' } else { L 'Este paso necesita la app en el reloj, y dejaste eso para después. Vuelve **Atrás** para instalarla, o déjalo también para después.' 'This step needs the app on the watch, and you left that for later. Go **Back** to install it, or leave this for later too.' })
      Add-Pasos @((L 'Mira el **reloj**: abrí la app en la esfera de Gemini y pregunta si puede grabar audio.' 'Look at the **watch**: I opened the app on the Gemini face and it asks whether it can record audio.'),
        (L 'Toca **Con la app en uso** (o **Mientras se usa la app**).' 'Tap **While using app**.'),
        (L 'Si no pregunta, abre **Multi Asistente** en el reloj, desliza hasta **Gemini** y tócalo.' 'If it does not ask, open **Multi Assistant** on the watch, swipe to **Gemini** and tap it.'))
      if ($e.completo) { Add-Parrafo (L 'Después dirá que falta activar el puente. Es normal: lo hacemos en un momento.' 'Then it says the bridge still has to be turned on. That is normal: we do it in a moment.') '#93A1AE' }
      Add-Parrafo (L 'Más adelante puede pedirte **Contactos**, la primera vez que le digas a Privado que llame o escriba a alguien. Es opcional.' 'Later it may ask for **Contacts**, the first time you tell Private to call or text someone. It is optional.') '#93A1AE'
      Add-Dibujo 'reloj' (L '¿Permitir que Multi Asistente grabe audio?' 'Allow Multi Assistant to record audio?') @((L '>Con la app en uso' '>While using app'))
      Add-Aviso; Set-Aviso (L 'Esperando el permiso en el reloj…' 'Waiting for the permission on the watch…')
      Set-Pie (New-Boton (L 'Continuar' 'Continue') { Complete-Paso }) @((New-Boton (L 'Lo haré después' 'I will do it later') { Complete-Paso 'omitido' } 'Suave')); $seguir.IsEnabled = $false
      if ($e.reloj) { Start-Tarea 'Request-Microfono' @($e.adb, $e.reloj.serie) { } }
    }; mira = 'Test-Microfono'; vigila = { param($r) if ($r -eq $true) { $seguir.IsEnabled = $true; Set-Aviso (L 'Listo: el reloj ya puede oírte.' 'Done: the watch can hear you.') 'bien' }
      elseif ($seguir.IsEnabled) { return }
      elseif ($null -eq $r) { Set-Aviso (L 'No veo el reloj, así que no puedo comprobarlo. Mira que siga en la Wi-Fi con **Depuración inalámbrica** encendida. Si ya diste el permiso, toca **Lo haré después**.' 'I cannot see the watch, so I cannot check. Make sure it is still on Wi-Fi with **Wireless debugging** on. If you already gave the permission, click **I will do it later**.') }
      else { Set-Aviso (L 'Esperando el permiso en el reloj…' 'Waiting for the permission on the watch…') } } }
  @{ id = 'clave'; titulo = @('Clave para Privado', 'Key for Private'); pinta = {
      Add-Parrafo (L '**Privado** usa una clave gratuita de Google que es solo tuya. Gemini y Duet no la necesitan: si no vas a usar Privado, sáltate este paso.' '**Private** uses a free Google key that is yours alone. Gemini and Duet do not need it: if you will not use Private, skip this step.')
      Add-Pasos @((L 'En el **teléfono**, abre la página de claves de Google con el botón de abajo, o escribe **aistudio.google.com/apikey** en el navegador. Entra con tu cuenta y crea una clave. Cópiala.' 'On the **phone**, open Google''s key page with the button below, or type **aistudio.google.com/apikey** in the browser. Sign in and create a key. Copy it.'),
        (L 'Abre **Multi Asistente** y entra en **Privado › Clave de API**.' 'Open **Multi Assistant** and go to **Private › API key**.'),
        (L 'Pega la clave y toca **Guardar en ambos**, con el reloj cerca.' 'Paste the key and tap **Save on both**, with the watch nearby.'))
      Add-Parrafo (L 'Trátala como una contraseña. **No la escribas en esta computadora ni se la mandes a nadie:** este asistente no la necesita.' 'Treat it like a password. **Do not type it on this computer or send it to anyone:** this assistant does not need it.') '#FFC491'
      Set-Pie (New-Boton (L 'Ya la guardé' 'I saved it') { Complete-Paso }) @((New-Boton (L 'Saltar' 'Skip') { Complete-Paso 'omitido' } 'Suave'))
      if ($e.telefono) {
        $f = New-Object Windows.Controls.WrapPanel
        foreach ($b in (New-Boton (L 'Abrir la página en el teléfono' 'Open the page on the phone') { Start-Tarea 'Open-Pagina' @($e.adb, $e.telefono.serie, 'https://aistudio.google.com/apikey') { } } 'Suave'), (New-Boton (L 'Abrir la app en el teléfono' 'Open the app on the phone') { Start-Tarea 'Open-App' @($e.adb, $e.telefono.serie) { } } 'Suave')) { $b.Margin = '0,0,12,12'; [void]$f.Children.Add($b) }
        [void]$hoja.Children.Add($f)
      }
      Add-Dibujo 'telefono' 'Multi Asistente › Privado' @((L '>Clave de API' '>API key')); Add-Dibujo 'telefono' (L 'Clave de API' 'API key') @('••••••••••••', (L '>Guardar en ambos' '>Save on both'))
    } }
  @{ id = 'puente'; titulo = @('Puente con Gemini y Duet', 'Bridge to Gemini and Duet'); completo = $true; pinta = {
      Add-Parrafo (L 'El puente hace que Gemini y Duet, en tu teléfono, usen el micrófono y el altavoz del reloj. Se vincula **una sola vez**.' 'The bridge makes Gemini and Duet, on your phone, use the watch''s microphone and speaker. It is paired **only once**.')
      Add-Pasos @((L 'Abre en el teléfono las apps de **Gemini** y de **Claude** (Duet) y comprueba que tienes la sesión iniciada. Con una basta.' 'Open the **Gemini** and **Claude** (Duet) apps on the phone and check that you are signed in. One is enough.'),
        (L 'Deja el teléfono **desbloqueado y con Wi-Fi**.' 'Keep the phone **unlocked and on Wi-Fi**.'),
        (L 'Marca la casilla de abajo, toca **Vincular** y **mira el teléfono**. Saldrán uno o dos avisos: marca **Permitir siempre** en cada uno y acepta. En una Wi-Fi que no sea tuya, acepta el segundo sin marcarlo.' 'Check the box below, click **Pair** and **look at the phone**. One or two prompts will appear: check **Always allow** on each and accept. On a Wi-Fi network that is not yours, accept the second one without checking it.'))
      $c = New-Object Windows.Controls.CheckBox; $c.Margin = '0,8,0,4'; $c.VerticalContentAlignment = 'Top'; $script:cEntiendo = $c
      $t = New-Texto (L '**Lo entiendo y lo acepto:** la app vinculada podrá hacer en mi teléfono lo mismo que una computadora autorizada (instalar apps, cambiar ajustes, ver la pantalla). Solo usa ese acceso para el puente.' `
          '**I understand and accept:** the paired app will be able to do on my phone what an authorized computer can (install apps, change settings, see the screen). It only uses that access for the bridge.') 15; $t.Margin = '8,-3,0,0'; $c.Content = $t
      [Windows.Automation.AutomationProperties]::SetName($c, (L 'Lo entiendo y lo acepto' 'I understand and accept')); $c.Add_Click({ $seguir.IsEnabled = [bool]($cEntiendo.IsChecked -and $e.telefono) }); [void]$hoja.Children.Add($c)
      Add-Dibujo 'telefono' (L '¿Permitir depuración?' 'Allow debugging?') @((L '>Permitir siempre desde este equipo|si' '>Always allow from this computer|si'), (L '>Permitir' '>Allow'))
      Add-Aviso; Set-Aviso ''; $script:noticia = $null
      Set-Pie (New-Boton (L 'Vincular' 'Pair') {
          if (-not $e.telefono) { return }
          Set-Ocupado $true; $e.vinculando = $true; Set-Aviso (L '**Mira el teléfono** y acepta los avisos. Tarda un par de minutos, y la conexión se corta y vuelve sola.' '**Look at the phone** and accept the prompts. It takes a couple of minutes, and the connection drops and comes back by itself.')
          Start-Tarea 'Connect-Puente' @(, $e.adb) { param($r) Set-Ocupado $false; $e.vinculando = $false
            if ($r.ok -and -not $r.abierto) { Complete-Paso; return }
            $script:noticia = $r.causa
            $dice = $(switch ($r.causa) {
                'ok' { L 'El puente quedó vinculado y activo.' 'The bridge is paired and on.' }
                'bloqueado' { L 'El teléfono está bloqueado. Desbloquéalo y toca otra vez **Vincular**.' 'The phone is locked. Unlock it and click **Pair** again.' }
                'siempre' { L 'Faltó marcar **Permitir siempre**. Toca otra vez **Vincular** y márcalo antes de aceptar.' '**Always allow** was not checked. Click **Pair** again and check it before accepting.' }
                'wifi' { L 'El teléfono no tiene Wi-Fi. Conéctalo y toca otra vez **Vincular**.' 'The phone has no Wi-Fi. Connect it and click **Pair** again.' }
                'aviso' { L 'Nadie aceptó el aviso en el teléfono. Toca otra vez **Vincular** y mira su pantalla.' 'Nobody accepted the prompt on the phone. Click **Pair** again and watch its screen.' }
                'activar' { L 'Quedó vinculado, pero falta encenderlo. En el teléfono abre **Multi Asistente** y toca **Activar el puente**: si falta algo, ahí lo dice. Cuando diga que está activo, toca **Ya está activo**.' 'It was paired but still has to be turned on. On the phone open **Multi Assistant** and tap **Turn on the bridge**: if something is missing, it says so there. When it says it is on, click **It is on**.' }
                default { L 'Perdí la conexión con el teléfono. Apaga y enciende **Depuración inalámbrica**, espera a que vuelva y toca otra vez **Vincular**. Si no se arregla, conecta el cable: funciona igual.' 'I lost the connection to the phone. Turn **Wireless debugging** off and on, wait for it to come back and click **Pair** again. If that does not fix it, plug in the cable: it works the same.' }
              })
            if ($r.abierto) { $dice += ' ' + (L 'No pude comprobar que se cerró la conexión temporal que abrí en el teléfono (puerto 5555). **Reinícialo cuando termines:** así se cierra seguro y no pierdes nada.' 'I could not check that the temporary connection I opened on the phone (port 5555) was closed. **Restart it when you finish:** that closes it for sure and you lose nothing.') }
            Set-Aviso $dice 'mal'
            if ($r.ok) { Set-Pie (New-Boton (L 'Continuar' 'Continue') { Complete-Paso }); return }
            if ($r.causa -eq 'activar') { Set-Pie (New-Boton (L 'Ya está activo' 'It is on') { Complete-Paso }) @((New-Boton (L 'Saltar' 'Skip') { Complete-Paso 'omitido' } 'Suave')) } }
        }) @((New-Boton (L 'Saltar' 'Skip') { Complete-Paso 'omitido' } 'Suave')); $seguir.IsEnabled = $false
    }; mira = 'Get-Oficiales'; vigila = { param($r) $e.telefono = $r.telefono; if ($noticia -in 'activar', 'ok') { return }; $seguir.IsEnabled = [bool]($cEntiendo.IsChecked -and $r.telefono)
      if ($noticia) { return }
      if (-not $r.telefono) { Set-Aviso (L 'No veo el teléfono. Desbloquéalo y comprueba que sigue en la Wi-Fi con **Depuración inalámbrica** encendida, o conecta el cable.' 'I cannot see the phone. Unlock it and check that it is still on Wi-Fi with **Wireless debugging** on, or plug in the cable.') 'mal' }
      elseif (-not $r.gemini -and -not $r.duet) { Set-Aviso (L 'En el teléfono no están ni la app de Google ni la de Claude. Instala al menos una desde Google Play.' 'Neither the Google app nor the Claude app is on the phone. Install at least one from Google Play.') 'mal' }
      elseif (-not $r.duet) { Set-Aviso (L 'Listo para vincular. No está la app de Claude: Duet no funcionará hasta que la instales, pero Gemini sí.' 'Ready to pair. The Claude app is not installed: Duet will not work until you install it, but Gemini will.') }
      else { Set-Aviso (L 'Veo tu teléfono. Marca la casilla y toca **Vincular**.' 'I can see your phone. Check the box and click **Pair**.') 'bien' } } }
  @{ id = 'caducidad'; titulo = @('Que no caduque', 'Keep it from expiring'); completo = $true; pinta = {
      Add-Parrafo (L 'Android olvida estas autorizaciones a los **7 días**. Con un ajuste se evita; si no, tendrías que vincular el puente cada semana.' 'Android forgets these authorizations after **7 days**. One setting avoids it; otherwise you would have to pair the bridge every week.')
      Add-Pasos @((L 'En el teléfono abrí las **Opciones de desarrollador**. Si no las ves, entra desde Ajustes.' 'On the phone I opened **Developer options**. If you do not see them, go in from Settings.'),
        (L 'Baja hasta la parte de **Depuración** y busca **Desactivar espera autorización adb** (o «Inhabilitar tiempo de espera de autorización de ADB»).' 'Scroll to the **Debugging** section and look for **Disable adb authorization timeout**.'),
        (L '**Enciéndelo.** Suena al revés, pero encendido quiere decir que no caducan.' '**Turn it on.** On means they do not expire.'))
      Add-Parrafo (L 'Vale para todas las computadoras que hayas autorizado. No toques **Revocar autorizaciones de depuración**, que está cerca y las borra todas.' 'It applies to every computer you have authorized. Do not tap **Revoke debugging authorizations**, which is nearby and erases them all.') '#93A1AE'
      Add-Dibujo 'telefono' (L 'Depuración' 'Debugging') @((L 'Depuración por USB|si' 'USB debugging|si'), (L '>Desactivar espera autorización adb|si' '>Disable adb authorization timeout|si'))
      Add-Aviso; Set-Aviso (L 'Esperando el cambio en el teléfono…' 'Waiting for the change on the phone…')
      Set-Pie (New-Boton (L 'Continuar' 'Continue') { Complete-Paso }) @((New-Boton (L 'Saltar' 'Skip') { Complete-Paso 'omitido' } 'Suave')); $seguir.IsEnabled = $false
      if ($e.telefono) { Start-Tarea 'Get-Dato' @($e.adb, $e.telefono.serie, 'am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS') { } }
    }; mira = 'Test-SinCaducidad'; vigila = { param($r) if ($r -eq $true) { $seguir.IsEnabled = $true; Set-Aviso (L 'Listo: ya no caducan.' 'Done: they no longer expire.') 'bien' }
      elseif ($seguir.IsEnabled) { return }
      elseif ($null -eq $r) { Set-Aviso (L 'No veo el teléfono, así que no puedo comprobarlo. Mira que siga en la Wi-Fi con **Depuración inalámbrica** encendida, o conecta el cable. Si ya lo encendiste, toca **Saltar**.' 'I cannot see the phone, so I cannot check. Make sure it is still on Wi-Fi with **Wireless debugging** on, or plug in the cable. If you already turned it on, click **Skip**.') }
      else { Set-Aviso (L 'Esperando el cambio en el teléfono…' 'Waiting for the change on the phone…') } } }
  @{ id = 'casa'; titulo = @('Google Home (opcional)', 'Google Home (optional)'); pinta = {
      Add-Parrafo (L 'Sirve para pedirle a **Privado** que controle luces, enchufes y televisores. Lo demás funciona sin esto, así que puedes saltarlo.' 'It lets you ask **Private** to control lights, plugs and TVs. Everything else works without it, so you can skip it.')
      Add-Parrafo (L '**No funciona con la app que acabas de instalar.** Google solo reconoce a una app por su firma, y la de esta versión es del autor. Tienes que compilar la tuya, y eso ya es un trabajo técnico:' '**It does not work with the app you just installed.** Google recognizes an app only by its signature, and this version carries the author''s. You have to build your own, which is technical work:') '#FFC491'
      Add-Pasos @((L 'Descarga el código y el SDK de Google Home, y **compila la app con tu firma**.' 'Download the code and the Google Home SDK, and **build the app with your signature**.'),
        (L 'En **console.cloud.google.com** crea un proyecto. En la pantalla de consentimiento elige **Externo** y añade como **usuario de prueba** la cuenta que tiene tu casa en Google Home.' 'At **console.cloud.google.com** create a project. On the consent screen choose **External** and add the account that has your home in Google Home as a **test user**.'),
        (L 'En **Credenciales** crea un **ID de cliente de OAuth** de tipo **Android**, con el paquete **com.oficial.gemini** y la huella **SHA-1** de tu firma.' 'Under **Credentials** create an **OAuth client ID** of type **Android**, with the package **com.oficial.gemini** and the **SHA-1** of your signature.'),
        (L 'Desinstala esta versión en los dos equipos, instala la tuya y repite la configuración. Después, en el teléfono: **Casa › Ver dispositivos › Conectar Google Home**.' 'Uninstall this version from both devices, install yours and repeat the setup. Then, on the phone: **Home › See devices › Connect Google Home**.'))
      Add-Parrafo (L 'Si usas un agente de inteligencia artificial, como Claude, Codex o Gemini, puede hacer casi todo contigo. Copia la petición y pégasela.' 'If you use an AI agent, such as Claude, Codex or Gemini, it can do most of this with you. Copy the request and paste it there.')
      $f = New-Object Windows.Controls.WrapPanel
      foreach ($b in (New-Boton (L 'Copiar petición para mi agente' 'Copy request for my agent') {
            [Windows.Clipboard]::SetText((L "Ayúdame a conectar Google Home con Multi Asistente. Lee https://github.com/LalitoDesarrollador/MultiAsistente, sobre todo AGENTS.md y docs/GOOGLE_HOME_SETUP.md, y guíame paso a paso: compilar la app con mi firma, crear el cliente de OAuth en Google Cloud e instalarla en mi teléfono y mi reloj. Dime qué debo aceptar yo y no me pidas contraseñas ni claves." `
                "Help me connect Google Home to Multi Assistant. Read https://github.com/LalitoDesarrollador/MultiAsistente, especially AGENTS.md and docs/GOOGLE_HOME_SETUP.md, and guide me step by step: build the app with my signature, create the OAuth client in Google Cloud and install it on my phone and watch. Tell me what I must accept myself and do not ask me for passwords or keys."))
            $this.Content = L 'Copiada' 'Copied' } 'Suave'), (New-Boton (L 'Abrir la guía completa' 'Open the full guide') { Start-Process 'https://github.com/LalitoDesarrollador/MultiAsistente/blob/main/docs/GOOGLE_HOME_SETUP.md' } 'Suave')) { $b.Margin = '0,0,12,12'; [void]$f.Children.Add($b) }
      [void]$hoja.Children.Add($f)
      Set-Pie (New-Boton (L 'Continuar' 'Continue') { Complete-Paso })
    } }
  @{ id = 'fin'; titulo = @('Listo', 'Done'); pinta = {
      $faltan = @($PASOS | Where-Object { $e.hechos[$_.id] -eq 'omitido' } | ForEach-Object { L $_.titulo[0] $_.titulo[1] })
      if ($faltan) { Add-Parrafo ((L 'Te falta: ' 'Still to do: ') + "**$($faltan -join ', ')**" + (L '. Puedes abrir este asistente otra vez para terminarlo.' '. You can open this assistant again to finish it.')) '#FFC491' }
      $script:lista = New-Object Windows.Controls.StackPanel; $lista.Margin = '0,0,0,8'; [void]$hoja.Children.Add($lista); [void]$lista.Children.Add((New-Texto (L 'Comprobando cómo quedó…' 'Checking how it went…') 15 '#93A1AE'))
      Start-Tarea 'Get-Resumen' @(, $e.adb) { param($r) $lista.Children.Clear()
        foreach ($f in @(@('telefono', (L 'App en el teléfono' 'App on the phone')), @('reloj', (L 'App en el reloj' 'App on the watch')), @('microfono', (L 'Permiso de micrófono en el reloj' 'Microphone permission on the watch')), @('puente', (L 'Puente con Gemini y Duet' 'Bridge to Gemini and Duet')), @('caducidad', (L 'Autorización que no caduca' 'Authorization that does not expire')))) {
          if ($f[0] -in 'puente', 'caducidad' -and -not $e.completo) { continue }
          $v = $r[$f[0]]; $signo, $color, $nota = if ($v) { [string][char]0x2713, '#91F4DC', '' } elseif ($null -eq $v) { '–', '#93A1AE', (L ': no pude mirarlo, está desconectado' ': I could not check, it is disconnected') } else { '!', '#FFC491', (L ': pendiente' ': pending') }
          $g = New-Object Windows.Controls.DockPanel; $m = New-Texto $signo 16 $color; $m.Width = 28; [void]$g.Children.Add($m); [void]$g.Children.Add((New-Texto ($f[1] + $nota))); [void]$lista.Children.Add($g)
        } }
      Add-Grupo (L 'Para terminar' 'To finish')
      Add-Pasos @((L 'En **los dos equipos**, apaga la **Depuración inalámbrica**: solo hacía falta para instalar.' 'On **both devices**, turn off **Wireless debugging**: it was only needed to install.'),
        $(if ($e.completo) { L 'En el **teléfono**, deja encendida la **Depuración por USB**, aunque no uses cable: sin ella el puente se apaga.' 'On the **phone**, leave **USB debugging** on, even if you use no cable: without it the bridge turns off.' }
          else { L 'En el **teléfono**, apaga también la **Depuración por USB**.' 'On the **phone**, turn off **USB debugging** too.' }))
      Add-Grupo (L 'Pruébala' 'Try it')
      Add-Pasos (@($(if ($e.completo) { L 'Con el teléfono desbloqueado, abre **Multi Asistente** en el reloj, desliza hasta **Gemini** o **Duet** y espera a leer **Te escucho**.' 'With the phone unlocked, open **Multi Assistant** on the watch, swipe to **Gemini** or **Duet** and wait until you read **I''m listening**.' })) +
        (L 'En el centro está **Privado**: tócalo y di «Pon un temporizador de cinco minutos».' 'In the center is **Private**: tap it and say “Set a timer for five minutes”.') +
        (L 'Para tenerla a mano, añade en el reloj el mosaico **Gemini, Privado y Duet**: mantén pulsado cualquier mosaico y toca **+**.' 'To keep it handy, add the **Gemini, Private and Duet** tile on the watch: press and hold any tile and tap **+**.') | Where-Object { $_ })
      Add-Enlace (L 'Manual y solución de problemas' 'Quick start and help') "https://github.com/LalitoDesarrollador/MultiAsistente/blob/main/docs/$(L 'MANUAL.md' 'ENGLISH.md')"
      Set-Pie (New-Boton (L 'Cerrar' 'Close') { $ventana.Close() })
    } }
)

function Update-Indice {
  $indice.Children.Clear(); $marca.Text = L 'Multi Asistente' 'Multi Assistant'; $ventana.Title = L 'Instalar Multi Asistente' 'Install Multi Assistant'
  for ($i = 0; $i -lt $PASOS.Count; $i++) {
    $p = $PASOS[$i]; if ($p.completo -and -not $e.completo) { continue }
    $ahora = $i -eq $e.paso; $hecho = $e.hechos[$p.id] -eq 'hecho'
    $g = New-Object Windows.Controls.DockPanel; $g.Margin = '0,0,0,13'
    $m = New-Texto $(if ($ahora) { [string][char]0x25CF } elseif ($hecho) { [string][char]0x2713 } else { [string][char]0x25CB }) 14 $(if ($ahora -or $hecho) { '#91F4DC' } else { '#52616E' }); $m.Width = 24; [void]$g.Children.Add($m)
    [void]$g.Children.Add((New-Texto (L $p.titulo[0] $p.titulo[1]) 15 $(if ($ahora) { '#FFFFFF' } else { '#93A1AE' }))); [void]$indice.Children.Add($g)
  }
}
function Show-Paso([int]$n) {
  $adelante = $n -ge $e.paso
  while ($PASOS[$n].completo -and -not $e.completo) { $n += if ($adelante) { 1 } else { -1 } }
  $e.paso = $n; $script:conflicto = $false; $script:tropiezo = $null; $script:desde = Get-Date; $script:proxima = Get-Date
  $hoja.Children.Clear(); $dibujos.Children.Clear(); $rollo.ScrollToTop(); Update-Indice
  $t = New-Texto (L $PASOS[$n].titulo[0] $PASOS[$n].titulo[1]) 30 '#FFFFFF'; $t.Margin = '0,0,0,18'; [void]$hoja.Children.Add($t)
  & $PASOS[$n].pinta
}
# Cada paso que espera algo de un equipo lo mira cada dos segundos, sin amontonar consultas.
function Watch-Paso {
  $p = $PASOS[$e.paso]
  if (-not $p.vigila -or $e.ocupado -or -not $e.adbListo -or (Get-Date) -lt $proxima -or @($tareas | Where-Object { $_.vigila }).Count) { return }
  $script:proxima = (Get-Date).AddSeconds(2)
  Start-Tarea $(if ($p.mira) { $p.mira } else { 'Get-Equipos' }) @(, $e.adb) $p.vigila $true
}

$reloj = New-Object Windows.Threading.DispatcherTimer; $reloj.Interval = [TimeSpan]::FromMilliseconds(150)
$reloj.Add_Tick({ Receive-Tareas; Watch-Paso })
$ventana.Add_Closing({ if ($e.ocupado -and [Windows.MessageBox]::Show((L 'Todavía está trabajando. ¿Cerrar de todos modos?' 'It is still working. Close anyway?'), $ventana.Title, 'YesNo', 'Warning') -ne 'Yes') { $_.Cancel = $true } })
# Un fallo inesperado se cuenta; no cierra la ventana.
$ventana.Dispatcher.Add_UnhandledException({ $_.Handled = $true; Set-Ocupado $false; if ($aviso) { Set-Aviso ((L 'Algo falló. Vuelve a intentarlo.' 'Something failed. Try again.') + " ($($_.Exception.Message))") 'mal' } })

if (-not $SinMostrar -and (-not $apk.telefono -or -not $apk.reloj -or -not (Test-Path -LiteralPath $e.adb))) { throw (L 'Faltan archivos del asistente. Vuelve a descargarlo.' 'Some of the assistant''s files are missing. Download it again.') }
Show-Paso 0
if ($SinMostrar) { return }
$ventana.Add_ContentRendered({ Start-Tarea 'Start-Adb' @(, $e.adb) { $e.adbListo = $true } $false; $tareas[$tareas.Count - 1].siempre = $true })
$reloj.Start(); [void]$ventana.ShowDialog(); $reloj.Stop()
# Si se cerró a medias, no se deja abierto el puerto temporal del teléfono. Después se apaga el servidor de ADB, que es solo de este asistente.
if ($e.vinculando -and $e.telefono) { foreach ($d in @(ConvertFrom-Devices (Invoke-Adb $e.adb @('devices') 6).salida)) { if ($d.serie -match ':5555$' -or $d.serie -eq $e.telefono.serie) { [void](Invoke-Adb $e.adb @('-s', $d.serie, 'usb') 6) } } }
[void](Invoke-Adb $e.adb @('kill-server') 8); $fondo.Dispose()
