package com.creepyaea.lgvideoplayer;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Videos {
    static final class Item {
        long id;
        String title = "", name = "", folder = "", path = "", mime = "";
        long duration, size, modified;
        int width, height;
        String volume = "";
        boolean removable = false; // true = tarjeta SD / volumen extraíble
        Uri uri() {
            // URI del volumen real (interno o SD): necesaria para que
            // eliminar permanente funcione también en la tarjeta.
            Uri base = volume == null || volume.isEmpty()
                    ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Video.Media.getContentUri(volume);
            return ContentUris.withAppendedId(base, id);
        }
        String folderKey() { return volume + "|" + folder; }
    }

    private Videos() {}

    // v27: cada menú/opción que se abre cambia el fondo en ciclo:
    // verde -> azul rey -> rosa -> verde...
    private static final int[] MENU_CYCLE = {0xFF2FA84F, 0xFF2545D3, 0xFFFF7BAC};
    private static int menuCycleIdx = 0;
    static synchronized int nextMenuColor() {
        int c = MENU_CYCLE[menuCycleIdx % MENU_CYCLE.length];
        menuCycleIdx++;
        return c;
    }
    // v33: letras de opciones ROJO OSCURO sin contorno,
    // fuente Vampire Wars (el contorno no se veía en su teléfono)
    static final int MENU_TEXT_TURQ = 0xFF8B0000;
    static final int MENU_OUTLINE_RED = 0xFFFF1A1A;
    static int menuTextColor(int bg) {
        return MENU_TEXT_TURQ;
    }
    static int shade(int color, float f) {
        int r = Math.min(255, Math.max(0, Math.round(((color >> 16) & 0xFF) * f)));
        int g = Math.min(255, Math.max(0, Math.round(((color >> 8) & 0xFF) * f)));
        int b = Math.min(255, Math.max(0, Math.round((color & 0xFF) * f)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        String[] proj = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.RELATIVE_PATH,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.VOLUME_NAME
        };
        try (Cursor c = ctx.getContentResolver().query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null,
                MediaStore.Video.Media.DATE_MODIFIED + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0);
                String metaTitle = nz(c.getString(1));
                it.name = nz(c.getString(2));
                // v12: nombre real del archivo (DISPLAY_NAME sin extensión),
                // no el TITLE de metadatos, que en muchos vídeos es la fecha
                // de grabación antigua incrustada en el archivo.
                it.title = stripExt(it.name);
                if (it.title.isEmpty()) it.title = stripExt(metaTitle);
                it.duration = c.getLong(3);
                it.size = c.getLong(4);
                it.modified = c.getLong(5);
                it.path = nz(c.getString(6));
                it.mime = nz(c.getString(7));
                it.width = c.getInt(8);
                it.height = c.getInt(9);
                it.volume = nz(c.getString(10));
                // v15: interno = volumen primario; cualquier otro volumen
                // (UUID de la tarjeta) es SD/extraíble. Se confirma además
                // con StorageManager cuando el volumen está montado.
                it.removable = !it.volume.isEmpty()
                        && !MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(it.volume)
                        && !MediaStore.VOLUME_EXTERNAL.equals(it.volume);
                if (!it.removable && !it.volume.isEmpty()) {
                    try {
                        android.os.storage.StorageManager sm = (android.os.storage.StorageManager)
                                ctx.getSystemService(Context.STORAGE_SERVICE);
                        if (sm != null) for (android.os.storage.StorageVolume v
                                : sm.getStorageVolumes()) {
                            String uuid = v.getUuid();
                            if (uuid != null && uuid.equalsIgnoreCase(it.volume))
                                it.removable = v.isRemovable();
                        }
                    } catch (Exception ignored) {}
                }
                it.folder = folderOf(it.path);
                out.add(it);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static String folderOf(String rel) {
        if (rel == null) return "Vídeos";
        String p = rel.replaceAll("/+$", "");
        if (p.isEmpty()) return "Vídeos";
        int i = p.lastIndexOf('/');
        return i >= 0 ? p.substring(i + 1) : p;
    }

    static String nz(String s) { return s == null ? "" : s; }

    static String stripExt(String s) {
        if (s == null) return "";
        int i = s.lastIndexOf('.');
        return i > 0 ? s.substring(0, i) : s;
    }

    static String fmtTime(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%02d:%02d", m, sec);
    }

    static String fmtSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.0f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024)
            return String.format(Locale.US, "%.1f MB", b / 1048576f);
        return String.format(Locale.US, "%.2f GB", b / 1073741824f);
    }
}
