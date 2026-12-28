package com.oficial.gemini.core.puente;

/** IMA ADPCM de 4 bits: la voz de 16 kHz pasa de 256 a 64 kbit/s. Cada bloque lleva su punto de partida y se entiende sin el anterior. */
public final class Adpcm {
  public static final int CABECERA = 3; // muestra de partida (16 bits, primero el byte bajo) e índice de paso
  private static final int[] PASO = {
    7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
    130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060,
    1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132,
    7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};
  private static final int[] AJUSTE = {-1, -1, -1, -1, 2, 4, 6, 8};
  private int previo, indice; // estado del codificador: un objeto por sentido, usado desde un solo hilo a la vez

  /** n debe ser par. Devuelve CABECERA + n/2 bytes. */
  public byte[] codificar(short[] pcm, int n) {
    if (n <= 0 || (n & 1) != 0) throw new IllegalArgumentException("muestras: " + n);
    byte[] b = new byte[CABECERA + n / 2]; int p = previo, i = indice;
    b[0] = (byte) p; b[1] = (byte) (p >> 8); b[2] = (byte) i;
    for (int k = 0; k < n; k++) {
      int d = pcm[k] - p, c = 0; if (d < 0) { c = 8; d = -d; }
      int q = PASO[i], v = q >> 3;
      if (d >= q) { c |= 4; d -= q; v += q; }
      q >>= 1; if (d >= q) { c |= 2; d -= q; v += q; }
      q >>= 1; if (d >= q) { c |= 1; v += q; }
      p = muestra((c & 8) != 0 ? p - v : p + v); i = paso(i + AJUSTE[c & 7]);
      b[CABECERA + (k >> 1)] |= (byte) ((k & 1) == 0 ? c : c << 4);
    }
    previo = p; indice = i; return b;
  }

  public static short[] decodificar(byte[] b, int desde) {
    int bytes = b.length - desde - CABECERA; if (bytes <= 0) throw new IllegalArgumentException("bloque corto");
    int p = (short) ((b[desde] & 255) | (b[desde + 1] << 8)), i = b[desde + 2] & 255; if (i >= PASO.length) throw new IllegalArgumentException("índice " + i);
    short[] s = new short[bytes * 2];
    for (int k = 0; k < s.length; k++) {
      int x = b[desde + CABECERA + (k >> 1)] & 255, c = (k & 1) == 0 ? x & 15 : x >> 4, q = PASO[i], v = q >> 3;
      if ((c & 4) != 0) v += q; if ((c & 2) != 0) v += q >> 1; if ((c & 1) != 0) v += q >> 2;
      p = muestra((c & 8) != 0 ? p - v : p + v); i = paso(i + AJUSTE[c & 7]); s[k] = (short) p;
    }
    return s;
  }

  private static int muestra(int v) { return Math.max(-32768, Math.min(32767, v)); }
  private static int paso(int i) { return Math.max(0, Math.min(PASO.length - 1, i)); }
}
