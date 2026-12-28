package com.oficial.gemini.core.puente;

import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Canal cifrado (AES-GCM) entre el reloj y el teléfono, sobre cualquier par de flujos. Clave de sesión derivada en cada conexión. */
public final class Canal implements Closeable {
  public static final byte HOLA = 0, MIC = 1, SALIDA = 2, PING = 3, PONG = 4, ESTADO = 5, CERRAR = 6, ABRIR = 7, ACUSE = 8, CORTAR = 9, NOTA = 10;
  /** Cambia con el protocolo: el reloj, la app del teléfono y el ayudante deben coincidir. */
  public static final int VERSION = 4;
  /** Apps que puede pedir el reloj. ABRIR lleva app, opciones e identificador de la llamada; CERRAR, el identificador. */
  public static final byte GEMINI = 1, DUET = 2;
  /** Opciones de ABRIR: seguir con la llamada tras un corte, y abrirla sin ocupar la pantalla del teléfono. */
  public static final byte REANUDAR = 1, OCULTA = 2, FONDO = 4;
  /** ESTADO lleva uno de estos valores, la app, el identificador de la llamada y el texto para el usuario. */
  public static final byte ESPERA = 0, LISTA = 1, COLGANDO = 2, FIN = 3, FALLO = 4;
  public static final int MUESTRAS = 320, HZ = 16000; // bloques de 20 ms
  private static final byte[] MARCA = {'p', 'u', 'e', 'n', 't', 'e', '0' + VERSION};
  /** Lo que puede tardar el saludo, y cuánto se espera después a la siguiente trama si el transporte lo permite. */
  public static final int SALUDO_MS = 6_000, LECTURA_MS = 10_000;
  private static final int MAXIMO = 4096;

  public static final class Trama { public final byte tipo; public final byte[] datos; Trama(byte t, byte[] d) { tipo = t; datos = d; } }

  private final Closeable cierre; private final DataInputStream in; private final DataOutputStream out;
  private final SecretKeySpec clave; private final byte dirTx, dirRx; private long tx, rx;
  /** Hora de la última trama recibida. */
  public volatile long visto;

  private Canal(Closeable s, DataInputStream i, DataOutputStream o, SecretKeySpec k, boolean servidor) {
    cierre = s; in = i; out = o; clave = k; dirTx = (byte) (servidor ? 1 : 2); dirRx = (byte) (servidor ? 2 : 1);
  }

  /** Ambos lados demuestran que tienen la clave antes de intercambiar audio. */
  public static Canal abrir(Socket s, byte[] maestra, boolean servidor) throws Exception {
    s.setTcpNoDelay(true); s.setSoTimeout(LECTURA_MS); return abrir(s.getInputStream(), s.getOutputStream(), s, maestra, servidor);
  }

  /** Para transportes sin límite de lectura: el cierre es lo único que desbloquea a quien lee o escribe. */
  public static Canal abrir(InputStream entrada, OutputStream salida, Closeable cierre, byte[] maestra, boolean servidor) throws Exception {
    java.util.Timer plazo = new java.util.Timer("saludo", true);
    plazo.schedule(new java.util.TimerTask() { @Override public void run() { cerrar(cierre); } }, SALUDO_MS);
    try { return saludar(entrada, salida, cierre, maestra, servidor); } catch (Exception e) { cerrar(cierre); throw e; } finally { plazo.cancel(); }
  }

  private static Canal saludar(InputStream entrada, OutputStream salida, Closeable s, byte[] maestra, boolean servidor) throws Exception {
    if (maestra.length < 16) throw new IOException("clave corta");
    DataInputStream i = new DataInputStream(new BufferedInputStream(entrada));
    DataOutputStream o = new DataOutputStream(new BufferedOutputStream(salida));
    byte[] mia = new byte[16], suya = new byte[16];
    new SecureRandom().nextBytes(mia); o.write(mia); o.flush(); i.readFully(suya);
    Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(maestra, "HmacSHA256"));
    m.update(servidor ? mia : suya); m.update(servidor ? suya : mia);
    Canal c = new Canal(s, i, o, new SecretKeySpec(Arrays.copyOf(m.doFinal(), 16), "AES"), servidor);
    c.enviar(HOLA, MARCA);
    Trama t = c.recibir(MARCA.length + 17); // hasta demostrar la clave no se acepta nada más largo
    if (t.tipo != HOLA || !Arrays.equals(t.datos, MARCA)) throw new IOException("saludo incorrecto");
    return c;
  }

  private Cipher cifra(int modo, byte dir, long n) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(modo, clave, new GCMParameterSpec(128, ByteBuffer.allocate(12).put(dir).put(new byte[3]).putLong(n).array()));
    return c;
  }

  public synchronized void enviar(byte tipo, byte[] datos) throws Exception {
    byte[] claro = new byte[datos.length + 1]; claro[0] = tipo; System.arraycopy(datos, 0, claro, 1, datos.length);
    byte[] x = cifra(Cipher.ENCRYPT_MODE, dirTx, tx++).doFinal(claro);
    if (x.length > MAXIMO) throw new IOException("trama grande");
    out.writeShort(x.length); out.write(x); out.flush();
  }

  /** Un solo hilo lector. */
  public Trama recibir() throws Exception { return recibir(MAXIMO); }
  private Trama recibir(int maximo) throws Exception {
    int n = in.readUnsignedShort(); if (n < 17 || n > maximo) throw new IOException("tamaño inválido");
    byte[] x = new byte[n]; in.readFully(x); visto = ahora();
    byte[] claro = cifra(Cipher.DECRYPT_MODE, dirRx, rx++).doFinal(x);
    return new Trama(claro[0], Arrays.copyOfRange(claro, 1, claro.length));
  }

  @Override public void close() { cerrar(cierre); }
  private static void cerrar(Closeable c) { try { c.close(); } catch (Exception e) { /* ya cerrado */ } }
  /** Reloj que solo avanza, en milisegundos. */
  public static long ahora() { return System.nanoTime() / 1_000_000; }

  public static byte[] pedido(byte app, int opciones, int id) { return ByteBuffer.allocate(6).put(app).put((byte) opciones).putInt(id).array(); }
  public static byte[] entero(int id) { return ByteBuffer.allocate(4).putInt(id).array(); }
  public static byte[] estado(byte estado, int app, int id, String texto) { byte[] x = texto.getBytes(java.nio.charset.StandardCharsets.UTF_8); return ByteBuffer.allocate(6 + x.length).put(estado).put((byte) app).putInt(id).put(x).array(); }
  /** Identificador dentro de una trama ABRIR o ESTADO. */
  public static int id(byte[] datos) { return ByteBuffer.wrap(datos).getInt(2); }
  public static String texto(byte[] datos) { return new String(datos, 6, datos.length - 6, java.nio.charset.StandardCharsets.UTF_8); }

  public static byte[] aBytes(short[] p, int n) { byte[] b = new byte[n * 2]; for (int i = 0; i < n; i++) { b[2 * i] = (byte) p[i]; b[2 * i + 1] = (byte) (p[i] >> 8); } return b; }
  public static short[] aPcm(byte[] b) { short[] p = new short[b.length / 2]; for (int i = 0; i < p.length; i++) p[i] = (short) ((b[2 * i] & 255) | (b[2 * i + 1] << 8)); return p; }
  public static int rms(short[] p, int n) { double e = 0; for (int i = 0; i < n; i++) e += p[i] * (double) p[i]; return n <= 0 ? 0 : (int) Math.round(Math.sqrt(e / n)); }
  public static byte[] hex(String s) { s = s.trim(); byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }

  /**
   * Cola de audio entre la red y la reproducción. Espera un colchón corto antes de sonar y guarda lo que llegue de golpe tras un atasco,
   * para no perder palabras; recupera ese retraso saltándose silencios mientras sobre más que la holgura. Si pasa del máximo, tira lo más antiguo.
   */
  public static final class Cola {
    private final java.util.ArrayDeque<short[]> q = new java.util.ArrayDeque<>(); private final int colchon, maximo, holgura; private boolean lista, completa;
    /** vacios: veces que se cortó el sonido a mitad de una frase. */
    public int descartes, vacios, saltados;
    public Cola(int colchon, int maximo, int holgura) { this.colchon = colchon; this.maximo = maximo; this.holgura = holgura; }
    public synchronized void poner(short[] p) { q.add(p); completa = false; while (q.size() > maximo) { q.poll(); descartes++; } notifyAll(); }
    /** Devuelve null si aún no hay suficiente. */
    public synchronized short[] sacar() {
      if (!lista) { if (q.size() < colchon) return null; lista = true; }
      short[] p = q.poll();
      while (p != null && q.size() > colchon + holgura && rms(p, p.length) < Compuerta.UMBRAL) { p = q.poll(); saltados++; }
      if (p == null) { lista = false; if (!completa) vacios++; } return p;
    }
    public synchronized short[] esperar(long ms) throws InterruptedException { short[] p = sacar(); if (p == null) { wait(ms); p = sacar(); } return p; }
    /** No vendrá más por ahora: que suene lo que quede aunque no llegue al colchón. */
    public synchronized void finDeTramo() { completa = true; if (!q.isEmpty()) { lista = true; notifyAll(); } }
    public synchronized void vaciar() { q.clear(); lista = false; }
    public synchronized int tam() { return q.size(); }
  }

  /**
   * Impide que el micrófono del reloj envíe lo que está sonando por su propio altavoz: sin esto la app
   * se oye a sí misma, se interrumpe y toma su respuesta por palabras del usuario.
   */
  public static final class Compuerta {
    public static final int UMBRAL = 30; // por debajo es silencio digital
    static final long COLA_ECO = 500, COLA_CORTE = 200, FIN_RESPUESTA = 1200, CALLADA_MAXIMO = 8000, ATASCO = 400, ATASCO_MAXIMO = 8000;
    private long hasta = Long.MIN_VALUE, ultimoAudio, calladaEn, llegada, mirada, sono = Long.MIN_VALUE / 2; private boolean callada;

    /** Llega un bloque de respuesta. pendienteMs es lo que falta por sonar, con este bloque. Devuelve false si debe descartarse. */
    public synchronized boolean suena(long ahora, int rms, long pendienteMs) {
      llegada = mirada = ahora;
      if (callada) {
        if (ahora - ultimoAudio > FIN_RESPUESTA || ahora - calladaEn > CALLADA_MAXIMO) callada = false;
        else { if (rms >= UMBRAL) ultimoAudio = ahora; return false; }
      }
      if (rms >= UMBRAL) { hasta = Math.max(hasta, ahora + pendienteMs + COLA_ECO); sono = ahora; }
      return true;
    }
    /** No hay nada que sonar. Si la respuesta interrumpida está a medias, es la red: ese rato no cuenta como que la app se haya callado. */
    public synchronized void enEspera(long ahora, boolean incompleta) {
      if (callada && incompleta && ahora - llegada > ATASCO) { ultimoAudio = ahora; calladaEn += ahora - mirada; }
      mirada = ahora;
    }
    /** true mientras el micrófono no debe enviarse. incompleta: falta por llegar parte de la respuesta, quizá por un atasco de la red. */
    public synchronized boolean cerrada(long ahora, boolean incompleta) { return ahora < hasta || (incompleta && !callada && ahora - sono < ATASCO_MAXIMO); }
    /** El usuario toma la palabra: se calla el resto de esta respuesta y se abre el micrófono. */
    public synchronized void interrumpir(long ahora) { callada = true; calladaEn = ultimoAudio = llegada = mirada = ahora; hasta = ahora + COLA_CORTE; }
  }
}
