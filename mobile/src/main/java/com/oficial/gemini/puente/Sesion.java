package com.oficial.gemini.puente;

import com.oficial.gemini.core.puente.Canal;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * Lleva el teléfono a lo que pide el reloj: una llamada con una sola app, o ninguna. Un solo hilo llama a paso();
 * pedir() y cancelar() pueden venir de otro. Regla principal: ninguna llamada abierta por el puente queda olvidada.
 * Si aparece tarde se cuelga, y si no se deja colgar sigue oyendo silencio en vez de recuperar el micrófono real.
 */
final class Sesion {
  static final int NINGUNA = 0;
  static final long DESBLOQUEO = 30_000, MIRADA = 1_000, APERTURA = 8_000, ASIENTO = 1_800, PERDIDA = 3_000, CUELGUE = 5_000, INSISTIR = 20_000, VIGILANCIA = 30_000, MARGEN = 2_000;
  static final int INTENTOS = 3;

  /** Lo que la sesión necesita del teléfono. abrir() y colgar() pueden tardar unos segundos. */
  interface Telefono {
    default boolean instalada(int app) { return true; }
    /** La app tiene abierto su micrófono de conversación. */
    boolean activa(int app);
    /** La app muestra en pantalla su botón de terminar, aunque tenga el micrófono en pausa. */
    boolean visible(int app);
    boolean llamadaTelefonica();
    boolean bloqueado();
    void encender();
    boolean abrir(int app);
    /** Devuelve false si no debía intentarse, p. ej. durante una llamada telefónica. */
    boolean colgar(int app, boolean soloEnPantalla);
    void desviarSalida(int app) throws Exception;
    void desviarMicrofono(int app) throws Exception;
    void retirar();
    void decir(byte estado, int app, int id, String texto);
  }

  /** Lo que quiere el reloj ahora. El identificador distingue una llamada de la anterior con la misma app. */
  private static final class Pedido { final int app, id; Pedido(int a, int i) { app = a; id = i; } }
  private static final Pedido NADA = new Pedido(NINGUNA, 0);
  private enum Fase { LIBRE, BLOQUEADO, ABRIENDO, ASENTANDO, LISTA, COLGANDO }

  private final Telefono tel; private final LongSupplier reloj; private final AtomicReference<Pedido> pedido = new AtomicReference<>(NADA);
  private volatile Fase fase = Fase.LIBRE; private volatile int app, id, rezagada; private volatile boolean agotado;
  private int intentos; private long desde, vista, soltada = -MARGEN, rezagadaHasta; private boolean reabrir, conVoz, enPausa, sigue; private long mirada; private String motivo; private volatile String averia;

  Sesion(Telefono tel, LongSupplier reloj) { this.tel = tel; this.reloj = reloj; }

  static String nombre(int app) { return app == Canal.DUET ? "Duet" : "Gemini"; }

  void pedir(int app, int id) { pedido.set(new Pedido(app, id)); }
  void cancelar() { pedido.set(NADA); }
  /** Un cierre atrasado de la llamada anterior no toca la nueva. */
  void cancelar(int id) { Pedido p = pedido.get(); if (p.id == id) pedido.compareAndSet(p, NADA); }
  /** El audio de la llamada en curso dejó de pasar: se cuelga y se dice por qué. Puede venir de otro hilo. */
  void averia(String texto) { averia = texto; }
  /** El ayudante anterior murió en plena llamada: se cuelga si sigue abierta. */
  void recuperar(int app) { vigilar(app); }

  /** La llamada sigue siendo la que el reloj pidió, así que puede reanudarla tras un corte. */
  boolean tiene(int id) { Pedido p = pedido.get(); return p.app != NINGUNA && p.id == id; }
  /** El reloj ya pidió otra llamada después de esa. */
  boolean otra(int id) { Pedido p = pedido.get(); return p.app != NINGUNA && p.id != id; }
  /** Esa llamada aún no ha terminado, aunque ya se esté colgando: su fin se avisará. */
  boolean atiende(int id) { return tiene(id) || (fase != Fase.LIBRE && this.id == id); }
  boolean ocupada() { return fase != Fase.LIBRE || pedido.get().app != NINGUNA; }
  /** App que hay que atender o vigilar, o NINGUNA. */
  int pendiente() { return fase != Fase.LIBRE ? app : rezagada; }
  /** Milisegundos hasta el próximo paso(); 0 si no hace falta hasta que haya otro pedido. */
  long espera() { return fase == Fase.LIBRE && pedido.get().app == NINGUNA ? (rezagada == NINGUNA ? 0 : 500) : agotado ? 500 : 50; }

  void paso() {
    Pedido p = pedido.get(); long t = reloj.getAsLong(); boolean quiere = p.app == app;
    // La misma app pedida otra vez sin haber llegado a colgar: la llamada en curso pasa a ser la nueva.
    if (quiere && p.id != id && fase != Fase.LIBRE && fase != Fase.COLGANDO) { id = p.id; if (fase == Fase.LISTA) decir(Canal.LISTA, nombre(app)); else esperar(); }
    switch (fase) {
      case LIBRE: libre(p, t); break;
      case BLOQUEADO:
        if (!quiere) terminar();
        else if (!tel.bloqueado()) abrir();
        else if (t - desde > DESBLOQUEO) fallar("El teléfono sigue bloqueado");
        break;
      case ABRIENDO:
        if (tel.activa(app)) { fase = Fase.ASENTANDO; desde = vista = t; }
        else if (t - desde > APERTURA) { vigilar(app); if (quiere) fallar("No se abrió la llamada de " + nombre(app)); else terminar(); }
        break;
      case ASENTANDO: case LISTA:
        if (tel.activa(app)) vista = t;
        if (!quiere) colgar(null);
        else if (averia != null) { pedido.compareAndSet(p, NADA); colgar(averia); }
        else if (t - vista > PERDIDA) {
          if (tel.visible(app)) vista = t; // micrófono en pausa, pero la conversación sigue
          else { if (tel.llamadaTelefonica()) vigilar(app); pedido.compareAndSet(p, NADA); terminar(); }
        }
        // Se espera a que la app haya arrancado con su propio micrófono: sustituirlo antes la atasca.
        else if (fase == Fase.ASENTANDO && t - desde >= ASIENTO && vista == t) escuchar(p);
        break;
      case COLGANDO: colgando(p, t); break;
    }
  }

  private void libre(Pedido p, long t) {
    if (rezagada != NINGUNA && rezagada != p.app) {
      if (tel.activa(rezagada)) { app = rezagada; id = 0; rezagada = NINGUNA; colgar(null); return; }
      if (tel.llamadaTelefonica()) rezagadaHasta = t + VIGILANCIA; else if (t > rezagadaHasta) rezagada = NINGUNA;
    }
    if (p.app == NINGUNA) return;
    boolean otra = tel.llamadaTelefonica();
    if (otra && t - soltada < MARGEN) return; // la app que se acaba de colgar tarda un momento en devolver el modo de audio
    app = p.app; id = p.id; rezagada = NINGUNA; reabrir = false; motivo = null;
    if (!tel.instalada(app)) { fallar("Falta instalar " + nombre(app) + " en el teléfono"); return; }
    if (otra) { fallar("Hay otra llamada en el teléfono"); return; }
    tel.encender();
    if (!tel.bloqueado()) { abrir(); return; }
    fase = Fase.BLOQUEADO; desde = reloj.getAsLong(); esperar();
  }

  private void colgando(Pedido p, long t) {
    if (!tel.activa(app)) {
      if (enPausa && !agotado) {
        // Con el micrófono en pausa, que no lo use no prueba que haya colgado: se mira si su botón sigue a la vista.
        if (t - mirada >= MIRADA) { mirada = t; sigue = tel.visible(app); }
        if (sigue) {
          if (t - desde <= CUELGUE) return;
          if (intentos < INTENTOS) { pulsarColgar(); return; }
          motivo = "No pude colgar: hazlo en el teléfono";
        }
      }
      if (reabrir && p.app == app && p.id == id) { reabrir = false; abrir(); } else terminar();
      return;
    }
    if (agotado && p.app != NINGUNA) {
      if (p.app == app && conVoz) { agotado = false; motivo = null; id = p.id; vista = t; fase = Fase.LISTA; decir(Canal.LISTA, nombre(app)); return; }
      if (pedido.compareAndSet(p, NADA)) tel.decir(Canal.FALLO, p.app, p.id, nombre(app) + " sigue abierto: ciérralo en el teléfono");
    }
    if (t - desde <= (agotado ? INSISTIR : CUELGUE)) return;
    if (!agotado && intentos >= INTENTOS) { agotado = true; olvidar(); if (!conVoz) silenciar(); decir(Canal.FALLO, "No pude colgar: hazlo en el teléfono"); }
    pulsarColgar();
  }

  private void esperar() { decir(Canal.ESPERA, fase == Fase.BLOQUEADO ? "Desbloquea el teléfono" : "Llamando a " + nombre(app) + "…"); }

  private void abrir() {
    fase = Fase.ABRIENDO; esperar();
    boolean ya = tel.activa(app);
    // Duet abre su altavoz por la vía rápida de Android: solo se puede desviar si la llamada empieza después.
    if (ya && app == Canal.DUET) { fase = Fase.COLGANDO; reabrir = true; enPausa = false; agotado = false; intentos = 0; pulsarColgar(); return; }
    try { tel.desviarSalida(app); } catch (Exception e) { fallar("Android no permitió desviar el audio"); return; }
    if (!ya && !tel.abrir(app)) { vigilar(app); fallar("No pude abrir " + nombre(app)); return; }
    desde = reloj.getAsLong();
  }

  private void escuchar(Pedido p) {
    try { tel.desviarMicrofono(app); conVoz = true; fase = Fase.LISTA; decir(Canal.LISTA, nombre(app)); }
    catch (Exception e) { pedido.compareAndSet(p, NADA); colgar("Android no permitió usar el micrófono del reloj"); }
  }

  private void colgar(String motivo) { this.motivo = motivo; reabrir = false; enPausa = !tel.activa(app); agotado = false; intentos = 0; fase = Fase.COLGANDO; decir(Canal.COLGANDO, "Colgando…"); pulsarColgar(); }
  /** Tras avisar de que no se pudo, solo se prueba el botón a la vista: no se abre más el panel de avisos. */
  private void pulsarColgar() { if (tel.colgar(app, agotado)) intentos++; desde = mirada = reloj.getAsLong(); sigue = true; }
  /** Si no se puede colgar una llamada que aún usa el micrófono del teléfono, que al menos oiga silencio. */
  private void silenciar() { try { tel.desviarMicrofono(app); } catch (Exception e) { /* seguirá intentando colgar */ } }
  private void vigilar(int app) { rezagada = app; rezagadaHasta = reloj.getAsLong() + VIGILANCIA; }
  private void olvidar() { Pedido p = pedido.get(); if (p.app == app && p.id == id) pedido.compareAndSet(p, NADA); }
  private void soltar() { tel.retirar(); conVoz = false; agotado = false; averia = null; soltada = reloj.getAsLong(); fase = Fase.LIBRE; }
  private void terminar() { String m = motivo; motivo = null; soltar(); decir(m == null ? Canal.FIN : Canal.FALLO, m == null ? "Llamada terminada" : m); }
  private void fallar(String texto) { olvidar(); soltar(); decir(Canal.FALLO, texto); }
  private void decir(byte estado, String texto) { tel.decir(estado, app, id, texto); }
}
