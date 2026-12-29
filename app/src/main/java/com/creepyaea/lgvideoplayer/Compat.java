package com.creepyaea.lgvideoplayer;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.IntentSender;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Compatibilidad Android 10 (API 29) en adelante sin cambiar la
 * interfaz ni el comportamiento en Android 13/16:
 * - Retroceso predictivo (API 33+) por reflexión; antes onBackPressed.
 * - Borrado permanente: createDeleteRequest (API 30+); en Android 10
 *   delete directo + consentimiento por elemento si Android lo pide.
 * - Barras del sistema: WindowInsetsController (API 30+); en
 *   Android 10 las banderas SYSTEM_UI clásicas con el mismo efecto.
 * - Insets: WindowInsets.Type (API 30+); antes insets de sistema +
 *   corte de pantalla (API 28+).
 */
final class Compat {
    private Compat() {}

    static boolean atLeast(int api) { return Build.VERSION.SDK_INT >= api; }

    static Object registerBack(Activity a, Runnable action) {
        if (!atLeast(33)) return null;
        try {
            Class<?> cbClass = Class.forName("android.window.OnBackInvokedCallback");
            Object cb = Proxy.newProxyInstance(cbClass.getClassLoader(),
                    new Class<?>[]{cbClass},
                    (proxy, method, args) -> {
                        if ("onBackInvoked".equals(method.getName())) action.run();
                        return null;
                    });
            Object dispatcher = Activity.class
                    .getMethod("getOnBackInvokedDispatcher").invoke(a);
            Class<?> dispClass = Class.forName("android.window.OnBackInvokedDispatcher");
            int priority = dispClass.getField("PRIORITY_DEFAULT").getInt(null);
            dispClass.getMethod("registerOnBackInvokedCallback", int.class, cbClass)
                    .invoke(dispatcher, priority, cb);
            return cb;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---------- Borrado permanente ----------
    private static List<Uri> pendingDelete;
    private static int pendingDeleteReq = -1;
    private static IntConsumer pendingDeleteDone;

    static void startDelete(Activity a, Collection<Uri> uris, int req,
                            IntConsumer done) throws Exception {
        List<Uri> list = new ArrayList<>();
        if (uris != null) for (Uri u : uris)
            if (u != null && !list.contains(u)) list.add(u);
        if (atLeast(30)) {
            PendingIntent pi = MediaStore.createDeleteRequest(
                    a.getContentResolver(), list);
            a.startIntentSenderForResult(pi.getIntentSender(), req, null, 0, 0, 0);
            return;
        }
        pendingDelete = list;
        pendingDeleteReq = req;
        pendingDeleteDone = done;
        deletePending(a);
    }

    private static void deletePending(Activity a) {
        new Thread(() -> {
            List<Uri> list = pendingDelete;
            if (list == null) return;
            List<Uri> remaining = new ArrayList<>(list);
            IntentSender consent = null;
            for (Uri u : list) {
                try {
                    a.getContentResolver().delete(u, null, null);
                    remaining.remove(u);
                } catch (RecoverableSecurityException e) {
                    consent = e.getUserAction().getActionIntent().getIntentSender();
                    break;
                } catch (Throwable ignored) {
                    remaining.remove(u);
                }
            }
            final IntentSender sender = consent;
            a.runOnUiThread(() -> {
                if (pendingDelete == null) return;
                if (sender != null && !remaining.isEmpty()) {
                    pendingDelete = remaining;
                    try {
                        a.startIntentSenderForResult(sender, pendingDeleteReq,
                                null, 0, 0, 0);
                        return;
                    } catch (Throwable ignored) {}
                }
                IntConsumer done = pendingDeleteDone;
                pendingDelete = null; pendingDeleteReq = -1; pendingDeleteDone = null;
                if (done != null) done.accept(sender == null
                        ? Activity.RESULT_OK : Activity.RESULT_CANCELED);
            });
        }).start();
    }

    static boolean onActivityResult(Activity a, int req, int res) {
        if (pendingDelete == null || req != pendingDeleteReq) return false;
        if (res != Activity.RESULT_OK) {
            IntConsumer done = pendingDeleteDone;
            pendingDelete = null; pendingDeleteReq = -1; pendingDeleteDone = null;
            if (done != null) done.accept(Activity.RESULT_CANCELED);
            return true;
        }
        deletePending(a);
        return true;
    }

    // ---------- Barras del sistema / insets ----------
    /** Contenido tras las barras (setDecorFitsSystemWindows es API 30+). */
    static void layoutBehindBars(Window w) {
        if (atLeast(30)) {
            w.setDecorFitsSystemWindows(false);
        } else {
            View decor = w.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    /** Estado siempre escondida; navegación sigue a la interfaz. */
    static void syncBars(Window w, boolean controlsVisible) {
        layoutBehindBars(w);
        if (atLeast(30)) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            c.hide(WindowInsets.Type.statusBars());
            if (controlsVisible) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                c.show(WindowInsets.Type.navigationBars());
            } else {
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.navigationBars());
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN; // estado escondida
            if (!controlsVisible)
                flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    /** Insets [izquierda, arriba, derecha, abajo] de barras + corte. */
    static int[] barsAndCutoutInsets(WindowInsets in) {
        if (atLeast(30)) {
            android.graphics.Insets bars = in.getInsets(
                    WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout());
            return new int[]{bars.left, bars.top, bars.right, bars.bottom};
        }
        int l = in.getSystemWindowInsetLeft(), t = in.getSystemWindowInsetTop();
        int r = in.getSystemWindowInsetRight(), b = in.getSystemWindowInsetBottom();
        try {
            android.view.DisplayCutout cut = in.getDisplayCutout();
            if (cut != null) {
                l = Math.max(l, cut.getSafeInsetLeft());
                t = Math.max(t, cut.getSafeInsetTop());
                r = Math.max(r, cut.getSafeInsetRight());
                b = Math.max(b, cut.getSafeInsetBottom());
            }
        } catch (Throwable ignored) {}
        return new int[]{l, t, r, b};
    }

    static File volumeDirectory(android.os.storage.StorageVolume v) {
        if (v == null) return null;
        if (atLeast(30)) {
            try { return v.getDirectory(); } catch (Throwable ignored) { return null; }
        }
        if (v.isPrimary()) return android.os.Environment.getExternalStorageDirectory();
        String uuid = v.getUuid();
        return uuid == null ? null : new File("/storage/" + uuid);
    }
}
