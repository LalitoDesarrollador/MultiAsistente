package com.oficial.gemini.puente;

import android.annotation.TargetApi;
import android.app.ActivityOptions;
import android.content.Context;
import android.graphics.PixelFormat;
import android.hardware.display.*;
import android.media.*;
import android.os.*;
import java.lang.reflect.Constructor;

/**
 * Pantalla virtual donde Gemini o Duet se abren sin ocupar la del teléfono. Lo que se dibuja en ella se descarta sin mirarlo.
 * No se salta el bloqueo: con el teléfono bloqueado, Android también oculta lo que hay aquí. A propósito no usa
 * ALWAYS_UNLOCKED, que quitaría el bloqueo en esta pantalla y en algunos Samsung estropea el gesto Atrás.
 */
@TargetApi(34)
final class PantallaOculta implements AutoCloseable {
  private static final int PUBLICA = 1, SOLO_LO_SUYO = 1 << 3, CERRAR_CONTENIDO = 1 << 8, CONFIABLE = 1 << 10, SIN_SONIDO_TACTIL = 1 << 13, FOCO_PROPIO = 1 << 14, SIN_ROBAR_FOCO = 1 << 16;
  private final HandlerThread hilo = new HandlerThread("pantalla-oculta"); private final ImageReader lector; private VirtualDisplay pantalla; final int id;

  // Varios de estos permisos de pantalla no son públicos: solo los acepta Android de quien llama con permisos de ADB.
  @android.annotation.SuppressLint("WrongConstant")
  PantallaOculta(Context ctx) throws Exception {
    hilo.start(); lector = ImageReader.newInstance(720, 1560, PixelFormat.RGBA_8888, 3);
    try {
      // Sin una superficie que se vacíe, Android da la pantalla por apagada y detiene la app.
      lector.setOnImageAvailableListener(r -> { try (Image i = r.acquireLatestImage()) { /* se descarta */ } catch (RuntimeException e) { /* cerrando */ } }, new Handler(hilo.getLooper()));
      Constructor<DisplayManager> k = DisplayManager.class.getDeclaredConstructor(Context.class); k.setAccessible(true);
      pantalla = k.newInstance(ctx).createVirtualDisplay(new VirtualDisplayConfig.Builder("GeminiAssistant", 720, 1560, 280).setSurface(lector.getSurface())
          .setFlags(PUBLICA | SOLO_LO_SUYO | CERRAR_CONTENIDO | CONFIABLE | SIN_SONIDO_TACTIL | FOCO_PROPIO | SIN_ROBAR_FOCO).setRequestedRefreshRate(10f).build());
      if (pantalla == null) throw new IllegalStateException("Android no creó la pantalla");
      id = pantalla.getDisplay().getDisplayId();
      // El teclado de una pantalla virtual saldría en la del teléfono.
      Object wm = Tareas.servicio("window", "android.view.IWindowManager"); wm.getClass().getMethod("setDisplayImePolicy", int.class, int.class).invoke(wm, id, 2);
    } catch (Throwable t) { close(); throw t; }
  }

  ActivityOptions en(ActivityOptions o) { return o.setLaunchDisplayId(id); }

  /** Después de colgar: cerrar la pantalla no basta para terminar la llamada, porque la llevan servicios de la app. */
  @Override public void close() { if (pantalla != null) pantalla.release(); lector.close(); hilo.quitSafely(); }
}
