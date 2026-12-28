package com.oficial.gemini.puente;

import android.annotation.TargetApi;
import android.app.ActivityOptions;
import android.content.*;
import android.content.pm.LauncherApps;
import android.media.*;
import android.net.*;
import android.os.*;
import android.os.Process;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import com.oficial.gemini.core.puente.Canal;
import com.oficial.gemini.core.puente.Voz;
import java.io.*;
import java.lang.reflect.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.Semaphore;

/**
 * Proceso del teléfono con permisos de ADB (app_process); lo arranca tools/puente.ps1, no la app. Cuando el reloj lo pide,
 * abre la llamada de Gemini o de Duet, sustituye su micrófono por la voz del reloj, le envía lo que la app reproduce y
 * cuelga al terminar. No guarda ni registra audio ni texto: solo niveles y tiempos. En reposo no hace nada.
 */
@TargetApi(34)
public final class Ayudante {
  private static final String T = "Puente", GEMINI = "com.google.android.googlequicksearchbox", DUET = "com.anthropic.aibo";
  private static final String ENLACE_GEMINI = "https://bard.google.com/android?source=bardshell&feature=liveconv";
  private static final Set<String> TAREAS = new HashSet<>(Arrays.asList("tareas", "tarea", "tasks", "task")), ABRIR_LIVE = new HashSet<>(Arrays.asList("abrir gemini live", "open gemini live"));
  private static final long GRACIA = 20_000; // sin oír al reloj, la llamada se cuelga pasado este tiempo; más de lo que él insiste (Enlace.Tiempos)
  private static final String CONTROL = "com.oficial.gemini.puente"; // órdenes de tools/puente.ps1
  private static final String PROVEEDOR = "com.oficial.gemini.puente"; // PuenteProvider
  private static final File MARCA = new File("/data/local/tmp/puente.llamada"); // app en llamada, por si este proceso muere

  private static final File REGISTRO = new File("/data/local/tmp/puente.log"); // lo lee tools/puente.ps1 -Registro; logcat se borra solo

  static synchronized void ev(String s) {
    Log.i(T, s);
    try (FileWriter w = new FileWriter(REGISTRO, REGISTRO.length() < 500_000)) { w.write(String.format(java.util.Locale.ROOT, "%1$tF %1$tT ", System.currentTimeMillis()) + s + "\n"); } catch (IOException e) { /* queda logcat */ }
  }
  static String causa(Throwable t) { while (t.getCause() != null) t = t.getCause(); return t.getClass().getSimpleName() + ": " + t.getMessage(); }
  static long ahora() { return SystemClock.elapsedRealtime(); }

  static final class Ctx extends ContextWrapper {
    Ctx(Context b) { super(b); }
    @Override public String getPackageName() { return "com.android.shell"; }
    @Override public String getOpPackageName() { return "com.android.shell"; }
    @Override public Context getApplicationContext() { return this; }
    @Override public AttributionSource getAttributionSource() { return new AttributionSource.Builder(Process.SHELL_UID).setPackageName("com.android.shell").build(); }
  }

  static Ctx ctx; static AudioManager am; static volatile int uidGemini, uidDuet;
  static volatile Canal canal; static volatile long relojVisto; static volatile int rtt = -1, rttMax;
  /** Cómo quiere el reloj la llamada en el teléfono: a la vista (0), Canal.FONDO o Canal.OCULTA. */
  static volatile int vista;
  static volatile int activas, modo; static final Canal.Cola mic = new Canal.Cola(6, 300, 25);
  /** La voz de la app hacia el reloj y la del reloj hacia la app. Duran lo que la llamada: un corte no pierde lo que iba de camino. */
  static final Voz.Emision salida = new Voz.Emision(); static volatile Voz.Recepcion entrada = new Voz.Recepcion();
  static volatile long ultimaVoz = -1; static volatile int rmsMic, rmsSal;
  static final Object aviso = new Object(); static Sesion sesion; static volatile byte[] ultimoEstado;

  static String nombre(int app) { return Sesion.nombre(app); }
  static String paquete(int app) { return app == Canal.DUET ? DUET : GEMINI; }
  static int uid(int app) { return app == Canal.DUET ? uidDuet : uidGemini; }
  static boolean activa(int app) { return (activas & app) != 0; }

  static void prepararContexto() throws Exception {
    Looper.prepareMainLooper();
    Class<?> at = Class.forName("android.app.ActivityThread"); Object th = at.getMethod("systemMain").invoke(null);
    ctx = new Ctx((Context) at.getMethod("getSystemContext").invoke(th));
    // El sistema de audio identifica al proceso por su aplicación; sin esto no deja crear pistas.
    android.app.Application ap = new android.app.Application(); Field b = ContextWrapper.class.getDeclaredField("mBase"); b.setAccessible(true); b.set(ap, ctx);
    Field ia = at.getDeclaredField("mInitialApplication"); ia.setAccessible(true); ia.set(th, ap);
    Class<?> bd = Class.forName("android.app.ActivityThread$AppBindData"); Constructor<?> bk = bd.getDeclaredConstructor(); bk.setAccessible(true); Object d = bk.newInstance();
    android.content.pm.ApplicationInfo ai = new android.content.pm.ApplicationInfo(); ai.packageName = "com.android.shell"; ai.uid = Process.SHELL_UID;
    Field af = bd.getDeclaredField("appInfo"); af.setAccessible(true); af.set(d, ai); Field ba = at.getDeclaredField("mBoundApplication"); ba.setAccessible(true); ba.set(th, d);
    Constructor<AudioManager> k = AudioManager.class.getDeclaredConstructor(Context.class); k.setAccessible(true); am = k.newInstance(ctx);
  }

  /**
   * Apps con conversación de voz abierta. A Gemini se le exige el modo de conversación para no tocar el dictado ni «Hey Google»,
   * salvo que haya otra llamada: entonces manda el modo de esa llamada y la conversación del puente puede seguir abierta.
   */
  static void vigilar(List<AudioRecordingConfiguration> l) {
    int r = 0;
    try {
      int m = am.getMode(); boolean propia = sesion != null && sesion.pendiente() == Canal.GEMINI && m != AudioManager.MODE_NORMAL;
      for (AudioRecordingConfiguration g : l) {
        int u = (Integer) AudioRecordingConfiguration.class.getMethod("getClientUid").invoke(g), f = g.getClientAudioSource();
        if (f != MediaRecorder.AudioSource.VOICE_RECOGNITION && f != MediaRecorder.AudioSource.VOICE_COMMUNICATION) continue;
        if (u == uidDuet) r |= Canal.DUET; else if (u == uidGemini && (m == 7 || propia)) r |= Canal.GEMINI;
      }
    } catch (Throwable t) { ev("vigilancia: " + causa(t)); }
    activas = r;
  }

  /** Un desvío de audio de una sola app en un solo sentido; se retira al cerrar o si este proceso muere. */
  static final class Desvio {
    static final String P = "android.media.audiopolicy.";
    final int app; final boolean entrada; final Object politica; final Class<?> pc; AudioTrack pista; AudioRecord grabadora; volatile boolean fin; final Thread hilo;

    Desvio(int app, boolean entrada) throws Exception {
      this.app = app; this.entrada = entrada;
      Class<?> rc = Class.forName(P + "AudioMixingRule"), rb = Class.forName(P + "AudioMixingRule$Builder"), mc = Class.forName(P + "AudioMix"), mb = Class.forName(P + "AudioMix$Builder"), pb = Class.forName(P + "AudioPolicy$Builder");
      pc = Class.forName(P + "AudioPolicy"); Object r = rb.getConstructor().newInstance();
      rb.getMethod("setTargetMixRole", int.class).invoke(r, rc.getField(entrada ? "MIX_ROLE_INJECTOR" : "MIX_ROLE_PLAYERS").getInt(null));
      rb.getMethod("addMixRule", int.class, Object.class).invoke(r, rc.getField("RULE_MATCH_UID").getInt(null), uid(app));
      if (!entrada) rb.getMethod("voiceCommunicationCaptureAllowed", boolean.class).invoke(r, true);
      Object m = mb.getConstructor(rc).newInstance(rb.getMethod("build").invoke(r));
      mb.getMethod("setFormat", AudioFormat.class).invoke(m, new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Canal.HZ).setChannelMask(entrada ? AudioFormat.CHANNEL_IN_MONO : AudioFormat.CHANNEL_OUT_MONO).build());
      mb.getMethod("setRouteFlags", int.class).invoke(m, mc.getField("ROUTE_FLAG_LOOP_BACK").getInt(null));
      Object mix = mb.getMethod("build").invoke(m), q = pb.getConstructor(Context.class).newInstance(ctx);
      pb.getMethod("addMix", mc).invoke(q, mix); politica = pb.getMethod("build").invoke(q);
      int res = (Integer) AudioManager.class.getMethod("registerAudioPolicy", pc).invoke(am, politica);
      if (res != 0) throw new IOException("Android rechazó el desvío: " + res);
      try {
        if (entrada) { pista = (AudioTrack) pc.getMethod("createAudioTrackSource", mc).invoke(politica, mix); mic.vaciar(); pista.play(); }
        else { grabadora = (AudioRecord) pc.getMethod("createAudioRecordSink", mc).invoke(politica, mix); grabadora.startRecording(); }
      } catch (Throwable t) { retirar(); throw new IOException(causa(t)); }
      hilo = new Thread(entrada ? this::bombearEntrada : this::bombearSalida, entrada ? "entrada" : "salida"); hilo.setDaemon(true); hilo.start();
    }

    void bombearEntrada() {
      short[] cero = new short[Canal.MUESTRAS]; boolean suena = true;
      while (!fin) {
        // En modo de llamada, escribir sin que la app tenga su micrófono abierto deja la vía atascada.
        if (modo == 3 && !activa(app)) { if (suena) { pista.pause(); pista.flush(); suena = false; } SystemClock.sleep(10); continue; }
        if (!suena) { mic.vaciar(); pista.play(); suena = true; }
        short[] b = mic.sacar(); if (b == null || modo == AudioManager.MODE_RINGTONE || modo == AudioManager.MODE_IN_CALL) b = cero; // con una llamada telefónica, lo que se diga junto al reloj no es para la app
        int r = Canal.rms(b, b.length); rmsMic = Math.max(rmsMic, r); if (r > 400) ultimaVoz = ahora();
        int k = pista.write(b, 0, b.length); if (k < 0) { averia("el micrófono", k); break; }
      }
    }

    void bombearSalida() {
      short[] b = new short[Canal.MUESTRAS]; long ultima = -1;
      while (!fin) {
        int n = grabadora.read(b, 0, b.length); if (n == AudioRecord.ERROR_DEAD_OBJECT) { averia("el altavoz", n); break; }
        if (n <= 0) { SystemClock.sleep(10); continue; }
        Arrays.fill(b, n, b.length, (short) 0); int r = Canal.rms(b, n); long t = ahora(); rmsSal = Math.max(rmsSal, r);
        if (r > Canal.Compuerta.UMBRAL) { if (ultima < 0 || t - ultima > 1500) ev(nombre(app) + " empieza a sonar" + (ultimaVoz > 0 ? ", " + (t - ultimaVoz) + " ms después de tu voz" : "")); ultima = t; }
        if (ultima > 0 && t - ultima < 400) salida.poner(b); else salida.fin();
      }
    }

    /** Android perdió el desvío, p. ej. porque se reinició su audio. Sin avisar, el reloj seguiría «escuchando» en vano. */
    void averia(String que, int error) { if (!fin) { ev("se perdió " + que + " de " + nombre(app) + ": " + error); sesion.averia("Se cortó el audio del teléfono: vuelve a llamar"); } }

    void retirar() { try { AudioManager.class.getMethod("unregisterAudioPolicy", pc).invoke(am, politica); } catch (Throwable t) { ev("al retirar: " + causa(t)); } }

    void cerrar() {
      fin = true; retirar(); // devuelve a la app su micrófono o su altavoz
      try { hilo.join(500); } catch (InterruptedException e) { /* salida */ }
      try { if (pista != null) pista.release(); if (grabadora != null) grabadora.release(); } catch (Throwable t) { /* ya liberadas */ }
      ev("retirado " + (entrada ? "micrófono" : "altavoz") + " de " + nombre(app));
    }
  }

  static final class Samsung implements Sesion.Telefono {
    private Desvio voz, altavoz; private PantallaOculta fuera; private android.app.ActivityManager.RunningTaskInfo antes; private boolean apartar; private final LauncherApps atajos; private final PowerManager pm; private PowerManager.WakeLock pantalla; private long renovada; private final Object ventanas; private final Method bloqueo;

    Samsung() throws Exception {
      Constructor<LauncherApps> k = LauncherApps.class.getDeclaredConstructor(Context.class); k.setAccessible(true); atajos = k.newInstance(ctx);
      pm = ctx.getSystemService(PowerManager.class);
      ventanas = Tareas.servicio("window", "android.view.IWindowManager"); bloqueo = Class.forName("android.view.IWindowManager").getMethod("isKeyguardLocked");
    }

    @Override public boolean activa(int app) {
      boolean si = Ayudante.activa(app);
      if (si && pantalla != null && ahora() - renovada > 10 * 60_000L) try { sostenerPantalla(); } catch (Throwable t) { ev("pantalla: " + causa(t)); }
      return si;
    }
    /** Con tope, por si algo se atasca, pero renovado mientras la llamada siga: si no, una de más de una hora se cortaría sola. */
    private void sostenerPantalla() { renovada = ahora(); pantalla.acquire(60 * 60_000L); }
    /** Se mira otra vez por si se instaló o reinstaló después de arrancar el puente. */
    @Override public boolean instalada(int app) { int u = uidDe(paquete(app)); if (app == Canal.DUET) uidDuet = u; else uidGemini = u; return u > 0; }
    @Override public boolean llamadaTelefonica() { int m = am.getMode(); return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || (m == AudioManager.MODE_IN_COMMUNICATION && !Ayudante.activa(Canal.DUET)); }
    @Override public boolean bloqueado() { try { return (Boolean) bloqueo.invoke(ventanas); } catch (Throwable t) { ev("bloqueo: " + causa(t)); return false; } }
    /** Solo enciende la pantalla: nunca desbloquea. */
    @Override public void encender() { if (!pm.isInteractive()) { Pantalla.orden("input", "keyevent", "KEYCODE_WAKEUP"); SystemClock.sleep(500); } }

    @Override public void desviarSalida(int app) throws Exception {
      if (altavoz != null) return; altavoz = new Desvio(app, false); ev("altavoz de " + nombre(app) + " preparado");
      // El teléfono se bloquearía a mitad de la llamada y con él se corta: mantiene su pantalla tenue mientras dura.
      try { pantalla = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "GeminiAssistant:puente"); pantalla.setReferenceCounted(false); sostenerPantalla(); } catch (Throwable t) { ev("pantalla: " + causa(t)); }
    }
    @Override public void desviarMicrofono(int app) throws Exception {
      voz = new Desvio(app, true); ev("micrófono desviado en " + nombre(app));
      // También con pantalla oculta, por si la app se abrió en la del teléfono de todos modos.
      if (apartar) try { ev(Tareas.alFondo(paquete(app), antes) ? nombre(app) + " pasa al fondo" : "su ventana está en la pantalla " + Tareas.dondeEsta(paquete(app)) + " (0 es la del teléfono)"); } catch (Throwable t) { ev("ventanas: " + causa(t)); }
      apartar = false;
    }
    @Override public void retirar() {
      if (voz != null) { voz.cerrar(); voz = null; } if (altavoz != null) { altavoz.cerrar(); altavoz = null; }
      if (fuera != null) { fuera.close(); fuera = null; } antes = null; apartar = false;
      try { if (pantalla != null && pantalla.isHeld()) pantalla.release(); } catch (Throwable t) { ev("pantalla: " + causa(t)); } pantalla = null;
    }

    @Override public boolean abrir(int app) {
      long t = ahora(); boolean ok;
      if (vista == Canal.OCULTA && fuera == null) try { fuera = new PantallaOculta(ctx); } catch (Throwable x) { ev("sin pantalla oculta: " + causa(x)); }
      apartar = vista != 0; antes = null;
      if (apartar) try { antes = Tareas.alFrente(); } catch (Throwable x) { ev("ventanas: " + causa(x)); }
      try { ok = app == Canal.DUET ? abrirDuet() : abrirGemini(); } catch (Throwable x) { ev("al abrir: " + causa(x)); ok = false; }
      ev("abrir " + nombre(app) + ": " + (ok ? "pedido" : "falló") + " en " + (ahora() - t) + " ms" + (fuera == null ? "" : " en la pantalla " + fuera.id)); return ok;
    }
    private Bundle opciones(ActivityOptions o) { return (fuera == null ? o : fuera.en(o)).toBundle(); }

    /** Duet publica el acceso directo «Chat de voz». */
    private boolean abrirDuet() {
      atajos.startShortcut(DUET, "aibo.quick-action.converse", null, opciones(ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)), Process.myUserHandle());
      return true;
    }

    /** Gemini no ofrece entrada directa a Live: se abre su pantalla, se elige «Tareas» y se pulsa su botón. */
    private boolean abrirGemini() throws Exception {
      Pantalla.orden("am", "start", "--display", String.valueOf(fuera == null ? 0 : fuera.id), "-a", "android.intent.action.VIEW", "-d", ENLACE_GEMINI, "-p", GEMINI);
      try (Pantalla p = new Pantalla()) {
        long t = ahora(); boolean elegido = false;
        while (ahora() - t < 6_000) {
          if (Ayudante.activa(Canal.GEMINI)) return true;
          AccessibilityNodeInfo n;
          // El modo que ya está elegido no se puede pulsar, así que repetirlo no cambia nada.
          if (!elegido && (n = p.enPantalla(GEMINI, TAREAS)) != null) { boolean cambio = Pantalla.pulsar(n); ev("modo Tareas " + (cambio ? "elegido" : "ya estaba")); elegido = true; if (cambio) SystemClock.sleep(500); }
          if ((elegido || ahora() - t > 2_000) && (n = p.enPantalla(GEMINI, ABRIR_LIVE)) != null && Pantalla.pulsar(n)) { if (!elegido) ev("sin selector de modo Tareas"); return true; }
          SystemClock.sleep(100);
        }
      }
      return Ayudante.activa(Canal.GEMINI);
    }

    @Override public boolean colgar(int app, boolean soloEnPantalla) {
      if (am.getMode() == AudioManager.MODE_IN_CALL) { ev("hay una llamada telefónica: no se toca"); return false; }
      String por = null; boolean duet = app == Canal.DUET; apartar = false;
      try (Pantalla p = new Pantalla()) { por = p.terminar(ctx, paquete(app), new HashSet<>(duet ? Arrays.asList("duet", "claude") : Arrays.asList("gemini", "google")), soloEnPantalla); } catch (Throwable t) { ev("al colgar: " + causa(t)); }
      if (por == null && !soloEnPantalla && fuera != null) try { if (Tareas.quitar(paquete(app), fuera.id)) por = "su ventana oculta"; } catch (Throwable t) { ev("al quitar la ventana: " + causa(t)); }
      ev("colgar " + nombre(app) + ": " + (por == null ? "botón no encontrado" : "por " + por)); return true;
    }
    @Override public boolean visible(int app) {
      try (Pantalla p = new Pantalla()) { return p.enPantalla(paquete(app), Pantalla.BOTONES) != null; } catch (Throwable t) { ev("al mirar: " + causa(t)); return false; }
    }

    @Override public void decir(byte estado, int app, int id, String texto) {
      ev("estado " + estado + " " + texto); byte[] d = Canal.estado(estado, app, id, texto);
      ultimoEstado = d; Canal c = canal; if (c != null) enviarEstado(c, d);
    }
  }

  static void enviarEstado(Canal c, byte[] d) { try { c.enviar(Canal.ESTADO, d); } catch (Exception e) { c.close(); } }
  static void avisar() { synchronized (aviso) { aviso.notifyAll(); } }

  /** Conexiones que aún no han demostrado tener la clave. Aparte, para que nadie en la Wi-Fi pueda agotar las de la app. */
  private static final Semaphore DE_LA_RED = new Semaphore(4), DE_LA_APP = new Semaphore(4);
  static Semaphore turnos(boolean porApp) { return porApp ? DE_LA_APP : DE_LA_RED; }

  /**
   * Manda la última conexión que pide la llamada; las anteriores se cierran. El reloj puede saludar por dos caminos a la vez y quedarse con uno,
   * así que saludar no basta.
   */
  static void atender(Closeable s, boolean porApp, java.util.concurrent.Callable<Canal> saludo) {
    Canal c = null; Voz.Recepcion oido = null; // la de la llamada de esta conexión: lo que llegue tarde no se mezcla con la siguiente
    try {
      try { c = saludo.call(); } finally { turnos(porApp).release(); }
      if (porApp) sostener();
      while (true) {
        Canal.Trama t = c.recibir();
        if (t.tipo == Canal.ABRIR && t.datos.length == 6 && (t.datos[0] == Canal.GEMINI || t.datos[0] == Canal.DUET)) { pedir(c, porApp, t.datos); oido = entrada; }
        if (canal != c) continue;
        relojVisto = ahora();
        if (t.tipo == Canal.MIC) { if (oido.recibir(t.datos, mic)) c.enviar(Canal.ACUSE, oido.acuse()); }
        else if (t.tipo == Canal.ACUSE) salida.acuse(t.datos, 0);
        else if (t.tipo == Canal.CORTAR) salida.vaciar();
        else if (t.tipo == Canal.CERRAR && t.datos.length == 4) {
          int id = java.nio.ByteBuffer.wrap(t.datos).getInt(); recordar(id); sesion.cancelar(id); avisar();
          if (!sesion.atiende(id)) enviarEstado(c, terminada(id)); // no hay nada que colgar: que el reloj no se quede esperando
        }
        else if (t.tipo == Canal.PING && t.datos.length == 12) {
          byte[] u = oido.acuse(), r = Arrays.copyOf(t.datos, 8 + u.length); System.arraycopy(u, 0, r, 8, u.length); c.enviar(Canal.PONG, r);
          rtt = java.nio.ByteBuffer.wrap(t.datos, 8, 4).getInt(); rttMax = Math.max(rttMax, rtt);
        }
        else if (t.tipo == Canal.NOTA) for (String l : new String(t.datos, java.nio.charset.StandardCharsets.UTF_8).split("\\R")) ev("  reloj " + l);
      }
    } catch (Throwable t) { if (c != null ? canal == c : !(t instanceof EOFException)) ev((c == null ? "conexión rechazada: " : "reloj desconectado: ") + causa(t)); }
    finally { synchronized (aviso) { if (c != null && canal == c) canal = null; } if (c != null) c.close(); try { s.close(); } catch (IOException e) { /* ya cerrado */ } }
  }

  static void tomar(Canal c, boolean porApp) {
    Canal previa; synchronized (aviso) { previa = canal; canal = c; relojVisto = ahora(); } if (previa != null) previa.close();
    rttMax = 0; salida.reconectar(c); ev("reloj conectado " + (porApp ? "a través de la app" : "por Wi-Fi"));
    Thread h = new Thread(() -> { try { while (canal == c) { byte[] d = salida.sacar(c, 1_000); if (d != null) c.enviar(Canal.SALIDA, d); } } catch (Exception e) { c.close(); } }, "voz"); h.setDaemon(true); h.start();
  }

  /** La app que trae el canal del reloj está en segundo plano y Android la congelaría: ADB sí puede arrancar su servicio. */
  static void sostener() {
    Thread h = new Thread(() -> Pantalla.orden("am", "start-foreground-service", "-n", "com.oficial.gemini/.puente.PuenteAudioService"), "sostener"); h.setDaemon(true); h.start();
  }

  static byte[] terminada(int id) { return Canal.estado(Canal.FIN, Sesion.NINGUNA, id, "Llamada terminada"); }

  private static final Object PEDIDOS = new Object();
  private static final ArrayDeque<Integer> conocidas = new ArrayDeque<>();
  static synchronized boolean recordar(int id) { if (conocidas.contains(id)) return false; conocidas.add(id); if (conocidas.size() > 8) conocidas.poll(); return true; }

  /** El reloj repite su petición en cada conexión: una llamada que ya se conoce sigue donde estaba y, si terminó, se le dice en vez de abrir otra. */
  static void pedir(Canal c, boolean porApp, byte[] d) {
    int id = Canal.id(d); boolean reanuda = (d[1] & Canal.REANUDAR) != 0, relevada, nueva = false;
    synchronized (PEDIDOS) { // aquí dentro no se envía nada: un reloj atascado no debe frenar a su siguiente conexión
      relevada = reanuda && sesion.otra(id);
      if (!relevada) {
        nueva = recordar(id) && !reanuda; if (nueva) salida.vaciar();
        if (canal != c) tomar(c, porApp);
        if (nueva) { entrada = new Voz.Recepcion(); mic.vaciar(); vista = d[1] & (Canal.OCULTA | Canal.FONDO); sesion.pedir(d[0], id); avisar(); }
      }
    }
    byte[] e = ultimoEstado;
    // Una llamada que ya tiene relevo solo espera su final. Si tomara el canal, dejaría sin él a la nueva.
    if (relevada) enviarEstado(c, terminada(id));
    else if (nueva) return;
    else if (e != null && Canal.id(e) == id) enviarEstado(c, e);
    else if (!sesion.atiende(id)) enviarEstado(c, terminada(id));
  }

  /** Solo la red local o la app de este teléfono, que trae el canal del reloj. En los dos casos hace falta la clave. */
  static boolean cercana(InetAddress a) { return a.isSiteLocalAddress() || a.isLoopbackAddress(); }

  static void escuchar(ServerSocket ss, byte[] clave) {
    while (true) try {
      Socket s = ss.accept(); boolean porApp = s.getInetAddress().isLoopbackAddress();
      if (!cercana(s.getInetAddress()) || !turnos(porApp).tryAcquire()) { s.close(); continue; }
      lanzar(s, porApp, () -> Canal.abrir(s, clave, true));
    } catch (Throwable t) { ev("red: " + causa(t)); SystemClock.sleep(1000); }
  }

  static void lanzar(Closeable s, boolean porApp, java.util.concurrent.Callable<Canal> saludo) throws IOException {
    try { Thread x = new Thread(() -> atender(s, porApp, saludo), "reloj"); x.setDaemon(true); x.start(); } catch (Throwable t) { turnos(porApp).release(); s.close(); throw t; }
  }

  /**
   * Con el ahorro de batería o la app inactiva, Android le corta la red, también hacia 127.0.0.1. Para entonces queda esta vía: una llamada
   * a su proveedor que no vuelve hasta que la app tenga un canal que dar. No gasta nada, pero mantiene cargado el proceso de la app.
   */
  static void recogerCanales(byte[] clave) {
    // Tras varios fallos seguidos (la app se está actualizando, o ya no está) se insiste mucho menos, pero sin rendirse.
    for (int fallos = 0; ; SystemClock.sleep(fallos < 5 ? 3_000 : 600_000)) {
      long desde = ahora();
      try (Proveedor p = new Proveedor()) {
        while (true) {
          ParcelFileDescriptor f = p.recoger(); FileDescriptor d = f.getFileDescriptor();
          // shutdown despierta a quien esté leyendo; close, no.
          Closeable cierre = () -> { synchronized (f) { if (d.valid()) { try { android.system.Os.shutdown(d, android.system.OsConstants.SHUT_RDWR); } catch (android.system.ErrnoException e) { /* ya cerrado */ } f.close(); } } };
          if (!turnos(true).tryAcquire()) { cierre.close(); continue; }
          lanzar(cierre, true, () -> Canal.abrir(new FileInputStream(d), new FileOutputStream(d), cierre, clave, true));
        }
      } catch (Throwable t) { ev("canal sin red: " + causa(t)); }
      fallos = ahora() - desde > 60_000 ? 1 : fallos + 1;
      if (fallos == 5) ev("sin canal sin red: con el ahorro de batería solo queda la Wi-Fi; vuelvo a probar cada 10 minutos");
    }
  }

  /** El proveedor de la app, como lo abre la orden «content» de Android, que no sabe devolver un canal. */
  static final class Proveedor implements Closeable {
    private final IBinder ficha = new Binder(); private final Class<?> tipo = Class.forName("android.app.IActivityManager");
    private final Object gestor = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null), proveedor;
    Proveedor() throws Exception {
      Object h = tipo.getMethod("getContentProviderExternal", String.class, int.class, IBinder.class, String.class).invoke(gestor, PROVEEDOR, 0, ficha, "puente");
      if (h == null) throw new IOException("la app no responde"); proveedor = h.getClass().getField("provider").get(h);
    }
    @SuppressWarnings("deprecation") ParcelFileDescriptor recoger() throws Exception {
      Bundle r = (Bundle) Class.forName("android.content.IContentProvider").getMethod("call", AttributionSource.class, String.class, String.class, String.class, Bundle.class)
          .invoke(proveedor, ctx.getAttributionSource(), PROVEEDOR, "recoger", null, null);
      ParcelFileDescriptor f = r == null ? null : r.getParcelable("canal"); if (f == null) throw new IOException("vino vacío"); return f;
    }
    @Override public void close() { try { tipo.getMethod("removeContentProviderExternal", String.class, IBinder.class).invoke(gestor, PROVEEDOR, ficha); } catch (Exception e) { /* murió la app */ } }
  }

  /** Atiende a tools/puente.ps1. «detener» cuelga antes de salir, para no dejar la app oyendo por el teléfono. */
  static void control(LocalServerSocket ls) {
    while (true) try (LocalSocket s = ls.accept()) {
      if (s.getPeerCredentials().getUid() != Process.myUid()) continue;
      s.setSoTimeout(2_000); String orden = new BufferedReader(new InputStreamReader(s.getInputStream())).readLine(), r = sesion.ocupada() ? "en llamada" : "listo";
      if ("detener".equals(orden)) {
        sesion.cancelar(); avisar(); for (long t = ahora(); sesion.ocupada() && ahora() - t < 15_000; ) SystemClock.sleep(100);
        r = sesion.ocupada() ? "no pude colgar" : "detenido";
      }
      s.getOutputStream().write((r + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8)); s.getOutputStream().flush();
      if (r.equals("detenido")) { ev("detenido"); System.exit(0); }
    } catch (Throwable t) { ev("control: " + causa(t)); SystemClock.sleep(200); }
  }

  static String ordenar(String orden) {
    try (LocalSocket s = new LocalSocket()) {
      s.connect(new LocalSocketAddress(CONTROL)); s.setSoTimeout(20_000); s.getOutputStream().write((orden + "\n").getBytes()); s.getOutputStream().flush();
      String r = new BufferedReader(new InputStreamReader(s.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)).readLine(); return r == null ? "sin respuesta" : r;
    } catch (IOException e) { return "apagado"; }
  }

  private static int marcada;
  static void marcar(int app) {
    if (app == marcada) return; marcada = app;
    try { if (app == Sesion.NINGUNA) MARCA.delete(); else try (FileWriter w = new FileWriter(MARCA)) { w.write(String.valueOf(app)); } } catch (IOException e) { ev("marca: " + causa(e)); }
  }
  static void recuperar() {
    try (BufferedReader r = new BufferedReader(new FileReader(MARCA))) { int app = Integer.parseInt(r.readLine().trim()); if (app == Canal.GEMINI || app == Canal.DUET) { ev("quedó una llamada de " + nombre(app) + " a medias"); sesion.recuperar(app); } }
    catch (Exception e) { /* no quedó ninguna */ }
  }

  /** Entrega el puerto y la clave a la app instalada, que solo los acepta de ADB y se los da al reloj emparejado. */
  static boolean publicar(int puerto, String clave) throws Exception {
    java.lang.Process p = new ProcessBuilder("content", "call", "--uri", "content://" + PROVEEDOR, "--method", "publicar", "--extra", "puerto:i:" + puerto, "--extra", "clave:s:" + clave, "--extra", "version:i:" + Canal.VERSION).redirectErrorStream(true).start();
    String r; try (BufferedReader i = new BufferedReader(new InputStreamReader(p.getInputStream()))) { r = i.readLine(); } p.waitFor(); return r != null && r.contains("listo=true");
  }

  static int uidDe(String paquete) { try { return ctx.getPackageManager().getPackageUid(paquete, 0); } catch (Exception e) { ev("no instalada: " + paquete); return -1; } }

  public static void main(String[] a) throws Exception {
    if (a.length > 0) { System.out.println(ordenar(a[0])); System.exit(0); }
    // El registro y la marca dicen cuándo se habla con cada asistente: que no los lea otra app.
    android.system.Os.umask(077); try { if (REGISTRO.exists()) android.system.Os.chmod(REGISTRO.getPath(), 0600); } catch (android.system.ErrnoException e) { /* sigue */ }
    // Un fallo en un hilo no debe matar el proceso: dejaría la llamada abierta con el micrófono del teléfono.
    Thread.setDefaultUncaughtExceptionHandler((h, t) -> ev("hilo " + h.getName() + ": " + causa(t)));
    LocalServerSocket ls; try { ls = new LocalServerSocket(CONTROL); } catch (IOException e) { ev("ya hay un ayudante"); System.exit(1); return; }
    prepararContexto(); uidGemini = uidDe(GEMINI); uidDuet = uidDe(DUET);
    HandlerThread ht = new HandlerThread("microfonos"); ht.start(); Handler h = new Handler(ht.getLooper());
    am.registerAudioRecordingCallback(new AudioManager.AudioRecordingCallback() { @Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> l) { vigilar(l); } }, h);
    modo = am.getMode(); am.addOnModeChangedListener(h::post, m -> { modo = m; vigilar(am.getActiveRecordingConfigurations()); });
    vigilar(am.getActiveRecordingConfigurations());
    sesion = new Sesion(new Samsung(), Ayudante::ahora);
    byte[] clave = new byte[32]; new SecureRandom().nextBytes(clave); StringBuilder hex = new StringBuilder(); for (byte b : clave) hex.append(String.format("%02x", b));
    ServerSocket ss = new ServerSocket(0);
    boolean listo = false; for (int i = 0; i < 5 && !(listo = publicar(ss.getLocalPort(), hex.toString())); i++) SystemClock.sleep(1000);
    if (!listo) { ev("la app no aceptó el enlace"); System.exit(1); }
    recuperar();
    Thread red = new Thread(() -> escuchar(ss, clave), "red"), ordenes = new Thread(() -> control(ls), "control"); red.setDaemon(true); red.start(); ordenes.setDaemon(true); ordenes.start();
    Thread canales = new Thread(() -> recogerCanales(clave), "canales"); canales.setDaemon(true); canales.start();
    ev("listo");

    long medida = 0;
    while (true) {
      synchronized (aviso) { aviso.wait(sesion.espera()); } // 0: hasta que llegue un pedido
      try {
        if (ahora() - relojVisto > GRACIA) { Canal c = canal; if (c != null) { ev("el reloj lleva " + GRACIA + " ms sin dar señales"); c.close(); } sesion.cancelar(); }
        sesion.paso(); marcar(sesion.pendiente());
      } catch (Throwable t) { ev("sesión: " + causa(t)); SystemClock.sleep(500); }
      long t = ahora(); if (t - medida >= 1000) { medida = t; int m = rmsMic, o = rmsSal; rmsMic = 0; rmsSal = 0; if (m > 0 || o > 0) ev("voz=" + m + " respuesta=" + o + " cola=" + mic.tam() + " descartes=" + mic.descartes + " cortes=" + mic.vacios + " red=" + rtt + " ms (máx " + rttMax + ")"); }
    }
  }
}
