package com.oficial.gemini.core.puente;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * La voz de un sentido de la llamada, comprimida y numerada. Vive lo que la llamada, no lo que la conexión: tras un corte se reenvía lo que
 * no llegó. Una trama son 40 ms: contador (2 bytes) y bloque {@link Adpcm}; con solo el contador marca el final de un tramo de voz.
 */
public final class Voz {
  private Voz() {}
  static final int BLOQUES = 2, VENTANA = 25, MAXIMO = 150; // 1 s sin confirmar y 6 s en espera
  private static int contador(byte[] d) { return ((d[0] & 255) << 8) | (d[1] & 255); }
  private static byte[] trama(int n, byte[] voz) { byte[] d = new byte[2 + voz.length]; d[0] = (byte) (n >> 8); d[1] = (byte) n; System.arraycopy(voz, 0, d, 2, voz.length); return d; }

  /** Lo que sale. Limita lo que va de camino: así, si el enlace se atasca, el retraso se queda aquí, donde se puede medir y descartar. */
  public static final class Emision {
    private final ArrayDeque<byte[]> cola = new ArrayDeque<>(), vuelo = new ArrayDeque<>();
    private final Adpcm adpcm = new Adpcm(); private final short[] junta = new short[BLOQUES * Canal.MUESTRAS];
    private int juntos, siguiente; private boolean abierto; private Object dueno;
    public int descartes, reenvios;

    /** Un bloque de 20 ms. */
    public synchronized void poner(short[] p) {
      System.arraycopy(p, 0, junta, juntos * Canal.MUESTRAS, Canal.MUESTRAS); abierto = true;
      if (++juntos == BLOQUES) cerrarTrama();
    }
    /** Deja de haber voz por ahora: el otro lado no debe esperar más para que suene lo que ya tiene. */
    public synchronized void fin() {
      if (!abierto) return; abierto = false;
      if (juntos > 0) { Arrays.fill(junta, juntos * Canal.MUESTRAS, junta.length, (short) 0); cerrarTrama(); }
      meter(new byte[0]);
    }
    private void cerrarTrama() { juntos = 0; meter(adpcm.codificar(junta, junta.length)); }
    private void meter(byte[] voz) { cola.add(trama(siguiente++ & 0xFFFF, voz)); recortar(); notifyAll(); }
    private void recortar() { while (cola.size() > MAXIMO) { cola.poll(); descartes++; } }

    /** Esta conexión toma el relevo y vuelve a enviar lo que la anterior no confirmó. */
    public synchronized void reconectar(Object conexion) {
      dueno = conexion; reenvios += vuelo.size(); while (!vuelo.isEmpty()) cola.addFirst(vuelo.pollLast()); recortar(); notifyAll();
    }
    /** Próxima trama, o null si en ese tiempo no hay nada que enviar o manda otra conexión. */
    public synchronized byte[] sacar(Object conexion, long ms) throws InterruptedException {
      long limite = System.nanoTime() + ms * 1_000_000;
      while (dueno == conexion) {
        if (!cola.isEmpty() && vuelo.size() < VENTANA) { byte[] d = cola.poll(); vuelo.add(d); return d; }
        long falta = (limite - System.nanoTime()) / 1_000_000; if (falta <= 0) return null; wait(falta);
      }
      return null;
    }
    /** El otro lado tiene todo hasta ese contador. */
    public synchronized void acuse(byte[] d, int desde) {
      if (d.length < desde + 2) return; int n = ((d[desde] & 255) << 8) | (d[desde + 1] & 255);
      while (!vuelo.isEmpty() && (short) (contador(vuelo.peek()) - n) <= 0) vuelo.poll(); notifyAll();
    }
    /** Olvida lo que aún no ha llegado, y le dice al otro lado que no lo espere. */
    public synchronized void vaciar() { cola.clear(); vuelo.clear(); juntos = 0; abierto = false; meter(new byte[0]); }
    /** Milisegundos de voz que aún no han llegado al otro lado. */
    public synchronized int atraso() { return (cola.size() + vuelo.size()) * BLOQUES * 20; }
  }

  /** Lo que llega: quita lo repetido, lo descomprime y lo deja en la cola de reproducción. */
  public static final class Recepcion {
    private static final int CADA = 5; private int ultimo, sinAcusar; private boolean alguna, abierto;
    /** Devuelve true si toca confirmar lo recibido. */
    public synchronized boolean recibir(byte[] d, Canal.Cola cola) {
      if (d.length < 2) throw new IllegalArgumentException("trama de voz corta");
      int n = contador(d); if (alguna && (short) (n - ultimo) <= 0) return true;
      ultimo = n; alguna = true;
      if (d.length == 2) { abierto = false; cola.finDeTramo(); sinAcusar = 0; return true; }
      abierto = true; short[] p = Adpcm.decodificar(d, 2);
      for (int i = 0; i + Canal.MUESTRAS <= p.length; i += Canal.MUESTRAS) cola.poner(Arrays.copyOfRange(p, i, i + Canal.MUESTRAS));
      if (++sinAcusar < CADA) return false; sinAcusar = 0; return true;
    }
    /** Último contador recibido, o nada si no ha llegado ninguno. */
    public synchronized byte[] acuse() { return alguna ? new byte[] {(byte) (ultimo >> 8), (byte) ultimo} : new byte[0]; }
    /** Aún falta por llegar parte de lo que el otro lado está diciendo. */
    public synchronized boolean abierto() { return abierto; }
  }
}
