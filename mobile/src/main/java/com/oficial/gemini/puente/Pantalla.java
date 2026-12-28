package com.oficial.gemini.puente;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.annotation.TargetApi;
import android.app.UiAutomation;
import android.content.Context;
import android.os.*;
import android.util.SparseArray;
import android.view.accessibility.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Maneja los botones de Gemini y Duet en el teléfono: busca, pulsa y termina la conversación con el propio
 * botón de la app, en su pantalla o en su aviso.
 * Nunca pulsa un botón que no pertenezca a esa app: «Colgar» también aparece en las llamadas telefónicas.
 */
@TargetApi(34)
final class Pantalla implements AutoCloseable {
  static final Set<String> BOTONES = new HashSet<>(Arrays.asList("colgar", "finalizar modo live", "finalizar", "finalizar llamada", "terminar", "hang up", "end call", "end live mode", "end"));
  private final HandlerThread hilo = new HandlerThread("pantalla"); private final UiAutomation ui;

  Pantalla() throws Exception {
    hilo.start(); Class<?> ci = Class.forName("android.app.IUiAutomationConnection");
    Constructor<?> cc = Class.forName("android.app.UiAutomationConnection").getDeclaredConstructor(); cc.setAccessible(true);
    Constructor<UiAutomation> k = UiAutomation.class.getDeclaredConstructor(Looper.class, ci); k.setAccessible(true);
    ui = k.newInstance(hilo.getLooper(), cc.newInstance());
    try {
      // Sin esta opción se desactivarían un momento los servicios de accesibilidad del usuario.
      UiAutomation.class.getMethod("connect", int.class).invoke(ui, UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
      AccessibilityServiceInfo i = ui.getServiceInfo();
      i.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS; ui.setServiceInfo(i);
    } catch (Throwable t) { close(); throw t; } // Android solo admite uno: si quedara registrado, no se podría volver a colgar
    SystemClock.sleep(300);
  }

  @Override public void close() { try { UiAutomation.class.getMethod("disconnect").invoke(ui); } catch (Throwable t) { /* ya desconectado */ } hilo.quit(); }

  private static String texto(CharSequence c) { return c == null ? "" : c.toString().trim(); }
  private static boolean es(CharSequence c, Set<String> s) { return s.contains(texto(c).toLowerCase(Locale.ROOT)); }

  static AccessibilityNodeInfo buscar(AccessibilityNodeInfo n, Set<String> nombres, int hondo) {
    if (n == null || hondo > 60) return null;
    if (n.isVisibleToUser() && (es(n.getText(), nombres) || es(n.getContentDescription(), nombres))) return n;
    for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = buscar(n.getChild(i), nombres, hondo + 1); if (r != null) return r; }
    return null;
  }

  /** Separa las filas de avisos cuya cabecera es exactamente el nombre de la app de las que, por estar plegadas, no dicen de quién son. */
  private static void filas(AccessibilityNodeInfo n, Set<String> app, List<AccessibilityNodeInfo> suyas, List<AccessibilityNodeInfo> anonimas, int hondo) {
    if (n == null || hondo > 60) return;
    if (texto(n.getViewIdResourceName()).endsWith(":id/expandableNotificationRow")) {
      if (buscar(n, app, 0) != null) suyas.add(n); else if (!conNombre(n, 0)) anonimas.add(n);
      return;
    }
    for (int i = 0; i < n.getChildCount(); i++) filas(n.getChild(i), app, suyas, anonimas, hondo + 1);
  }
  private static boolean conNombre(AccessibilityNodeInfo n, int hondo) {
    if (n == null || hondo > 60) return false;
    if (n.isVisibleToUser() && texto(n.getViewIdResourceName()).endsWith(":id/app_name_text")) return true;
    for (int i = 0; i < n.getChildCount(); i++) if (conNombre(n.getChild(i), hondo + 1)) return true;
    return false;
  }

  static boolean pulsar(AccessibilityNodeInfo n) { for (int i = 0; n != null && i < 6; i++, n = n.getParent()) if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return false; }

  private List<AccessibilityNodeInfo> raices(String paquete) {
    List<AccessibilityNodeInfo> l = new ArrayList<>();
    SparseArray<List<AccessibilityWindowInfo>> todas = ui.getWindowsOnAllDisplays(); // también la pantalla oculta
    for (int i = 0; i < todas.size(); i++) for (AccessibilityWindowInfo w : todas.valueAt(i)) { AccessibilityNodeInfo r = w.getRoot(); if (r != null && paquete.contentEquals(texto(r.getPackageName()))) l.add(r); }
    return l;
  }

  AccessibilityNodeInfo enPantalla(String paquete, Set<String> nombres) { for (AccessibilityNodeInfo r : raices(paquete)) { AccessibilityNodeInfo n = buscar(r, nombres, 0); if (n != null) return n; } return null; }

  static void orden(String... c) { try { new ProcessBuilder(c).redirectErrorStream(true).start().waitFor(); } catch (Exception e) { /* se comprueba por el resultado */ } }

  /** Devuelve por dónde se pulsó, o null si no encontró el botón. */
  String terminar(Context ctx, String paquete, Set<String> app, boolean soloEnPantalla) {
    AccessibilityNodeInfo n = enPantalla(paquete, BOTONES); if (n != null && pulsar(n)) return "pantalla";
    if (soloEnPantalla) return null;
    boolean encendida = ctx.getSystemService(PowerManager.class).isInteractive();
    if (!encendida) { orden("input", "keyevent", "KEYCODE_WAKEUP"); SystemClock.sleep(500); }
    orden("cmd", "statusbar", "expand-notifications"); SystemClock.sleep(800);
    String por = null;
    for (int v = 0; v < 2 && por == null; v++) {
      List<AccessibilityNodeInfo> f = new ArrayList<>(), anonimas = new ArrayList<>(); for (AccessibilityNodeInfo r : raices("com.android.systemui")) filas(r, app, f, anonimas, 0);
      for (AccessibilityNodeInfo x : f) { n = buscar(x, BOTONES, 0); if (n != null && pulsar(n)) { por = "aviso"; break; } }
      if (por == null && v == 0) { for (AccessibilityNodeInfo x : f.isEmpty() ? anonimas : f) x.performAction(AccessibilityNodeInfo.ACTION_EXPAND); SystemClock.sleep(600); }
    }
    orden("cmd", "statusbar", "collapse"); if (!encendida) orden("input", "keyevent", "KEYCODE_SLEEP");
    return por;
  }
}
