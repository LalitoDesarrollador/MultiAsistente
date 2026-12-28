package com.oficial.gemini.puente;

import android.app.ActivityManager.RunningTaskInfo;
import android.content.Intent;
import android.os.*;
import java.util.List;

/** Ventanas abiertas en el teléfono y en la pantalla oculta. */
final class Tareas {
  private Tareas() { }

  static Object servicio(String nombre, String interfaz) throws Exception {
    IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, nombre);
    return Class.forName(interfaz + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
  }
  private static Object gestor() throws Exception { return servicio("activity_task", "android.app.IActivityTaskManager"); }

  /** De la más reciente a la más antigua. */
  @SuppressWarnings("unchecked") private static List<RunningTaskInfo> todas(Object gestor) throws Exception {
    return (List<RunningTaskInfo>) gestor.getClass().getMethod("getTasks", int.class, boolean.class, boolean.class, int.class).invoke(gestor, 50, false, false, -1);
  }
  private static int pantalla(RunningTaskInfo t) throws Exception { return Class.forName("android.app.TaskInfo").getField("displayId").getInt(t); }
  private static boolean es(RunningTaskInfo t, String paquete) { return t.topActivity != null && paquete.equals(t.topActivity.getPackageName()); }

  /** Pantalla donde está la app: 0 es la del teléfono, -1 si no tiene ninguna ventana. */
  static int dondeEsta(String paquete) throws Exception { for (RunningTaskInfo t : todas(gestor())) if (es(t, paquete)) return pantalla(t); return -1; }

  /** Lo que se está viendo en el teléfono, o null. */
  static RunningTaskInfo alFrente() throws Exception { for (RunningTaskInfo t : todas(gestor())) if (pantalla(t) == 0) return t; return null; }

  /** Quita la app de la vista y vuelve a lo que había antes. No la cierra: la llamada sigue en su servicio. Si ya no está al frente, no toca nada. */
  static boolean alFondo(String paquete, RunningTaskInfo antes) throws Exception {
    RunningTaskInfo ahora = alFrente(); if (ahora == null || !es(ahora, paquete)) return false;
    if (antes == null || es(antes, paquete) || antes.baseIntent.hasCategory(Intent.CATEGORY_HOME)) { Pantalla.orden("input", "keyevent", "KEYCODE_HOME"); return true; }
    Object g = gestor();
    g.getClass().getMethod("moveTaskToFront", Class.forName("android.app.IApplicationThread"), String.class, int.class, int.class, Bundle.class).invoke(g, null, "com.android.shell", antes.taskId, 0, null);
    return true;
  }

  /** Cierra la ventana de la app solo si está en esa pantalla, como al quitarla de las recientes. Funciona con el teléfono bloqueado. */
  static boolean quitar(String paquete, int pantalla) throws Exception {
    boolean alguna = false; Object g = gestor();
    for (RunningTaskInfo t : todas(g)) if (pantalla(t) == pantalla && es(t, paquete)) alguna |= (Boolean) g.getClass().getMethod("removeTask", int.class).invoke(g, t.taskId);
    return alguna;
  }
}
