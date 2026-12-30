package com.creepyaea.lgvideoplayer;

import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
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
        Uri uriOverride; // v53: respaldo Files (no indexado como video)
        Uri uri() {
            // URI del volumen real (interno o SD): necesaria para que
            // eliminar permanente funcione también en la tarjeta.
            Uri base = volume == null || volume.isEmpty()
                    ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Video.Media.getContentUri(volume);
            return uriOverride != null ? uriOverride : ContentUris.withAppendedId(base, id);
        }
        String folderKey() { return volume + "|" + folder; }
    }

    private Videos() {}

    // v50: favoritos COMPARTIDOS con la Galería (su FavoritesProvider,
    // solo acepta Galería/Reproductor). Sin Galería instalada se usa
    // un conjunto local y se migra al proveedor cuando aparezca.
    private static final Uri FAV_URI =
            Uri.parse("content://com.creepyaea.lggallery.favoritos/favoritos");

    static String canonicalFav(String s) {
        if (s == null) return "";
        try {
            Uri u = Uri.parse(s);
            java.util.List<String> seg = u.getPathSegments();
            if ("media".equals(u.getAuthority()) && seg.size() >= 4
                    && ("video".equals(seg.get(seg.size() - 3))
                        || "images".equals(seg.get(seg.size() - 3)))) {
                return "content://media/external/" + seg.get(seg.size() - 3)
                        + "/media/" + seg.get(seg.size() - 1);
            }
        } catch (Exception ignored) {}
        return s;
    }

    private static SharedPreferences favPrefs(Context ctx) {
        return ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE);
    }

    // v52: sincronización por TRES vías (el proveedor solo no llegaba
    // en su teléfono): proveedor + broadcast explícito a la Galería +
    // archivo compartido Download/LGApps/favoritos.txt vía MediaStore.
    private static Set<String> localFavs(Context ctx) {
        Set<String> local = new HashSet<>();
        for (String s : favPrefs(ctx).getStringSet("fav_uris", new HashSet<>()))
            local.add(canonicalFav(s));
        return local;
    }
    private static void saveLocal(Context ctx, Set<String> set) {
        favPrefs(ctx).edit().putStringSet("fav_uris", new HashSet<>(set)).commit();
    }
    static Set<String> sharedFileFavs(Context ctx) {
        Set<String> out = new HashSet<>();
        // vía MediaStore Downloads
        try (Cursor c = ctx.getContentResolver().query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Downloads._ID},
                MediaStore.Downloads.DISPLAY_NAME + "=? AND "
                        + MediaStore.Downloads.RELATIVE_PATH + " LIKE ?",
                new String[]{"favoritos.txt", "%LGApps%"}, null)) {
            while (c != null && c.moveToNext()) {
                Uri u = ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0));
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        ctx.getContentResolver().openInputStream(u), "UTF-8"))) {
                    String line;
                    while ((line = r.readLine()) != null)
                        if (!line.trim().isEmpty()) out.add(canonicalFav(line.trim()));
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        // vía archivo directo (si el sistema lo permite)
        try {
            File f = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "LGApps/favoritos.txt");
            if (f.exists()) try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null)
                    if (!line.trim().isEmpty()) out.add(canonicalFav(line.trim()));
            }
        } catch (Exception ignored) {}
        return out;
    }
    private static void writeSharedFile(Context ctx, Set<String> set) {
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                for (String s : set) sb.append(s).append("\n");
                byte[] bytes = sb.toString().getBytes("UTF-8");
                Uri target = null;
                try (Cursor c = ctx.getContentResolver().query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.Downloads._ID},
                        MediaStore.Downloads.DISPLAY_NAME + "=? AND "
                                + MediaStore.Downloads.RELATIVE_PATH + " LIKE ? AND "
                                + MediaStore.Downloads.OWNER_PACKAGE_NAME + "=?",
                        new String[]{"favoritos.txt", "%LGApps%",
                                ctx.getPackageName()}, null)) {
                    if (c != null && c.moveToFirst())
                        target = ContentUris.withAppendedId(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0));
                } catch (Exception ignored) {}
                if (target == null) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, "favoritos.txt");
                    v.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                    v.put(MediaStore.Downloads.RELATIVE_PATH, "Download/LGApps");
                    target = ctx.getContentResolver().insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                }
                if (target != null) try (OutputStream os =
                        ctx.getContentResolver().openOutputStream(target, "wt")) {
                    if (os != null) os.write(bytes);
                }
            } catch (Exception ignored) {}
        }).start();
    }
    private static void broadcastFav(Context ctx, String key, boolean fav) {
        try {
            Intent i = new Intent("com.creepyaea.lggallery.FAVORITO");
            i.setComponent(new ComponentName("com.creepyaea.lggallery",
                    "com.creepyaea.lggallery.FavoritesReceiver"));
            i.putExtra("uri", key); i.putExtra("fav", fav);
            i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            ctx.sendBroadcast(i);
        } catch (Exception ignored) {}
    }
    static Set<String> favorites(Context ctx) {
        Set<String> out = localFavs(ctx);
        out.addAll(sharedFileFavs(ctx));
        try (Cursor c = ctx.getContentResolver().query(
                FAV_URI, new String[]{"uri"}, null, null, null)) {
            while (c != null && c.moveToNext()) if (c.getString(0) != null)
                out.add(canonicalFav(c.getString(0)));
        } catch (Exception ignored) {}
        return out;
    }
    /** v52: reenvía todos los favoritos conocidos a la Galería
     *  (broadcast + archivo) al abrir el Reproductor. */
    static void syncFavorites(Context ctx) {
        new Thread(() -> {
            Set<String> all = favorites(ctx);
            for (String k : all) broadcastFav(ctx, k, true);
            writeSharedFile(ctx, all);
        }).start();
    }
    static boolean isFavorite(Context ctx, String uri) {
        return favorites(ctx).contains(canonicalFav(uri));
    }
    static void setFavorite(Context ctx, String uri, boolean fav) {
        String key = canonicalFav(uri);
        Set<String> local = localFavs(ctx);
        if (fav) local.add(key); else local.remove(key);
        saveLocal(ctx, local);
        // 1) proveedor de la Galería
        try {
            if (fav) {
                ContentValues v = new ContentValues(); v.put("uri", key);
                ctx.getContentResolver().insert(FAV_URI, v);
            } else ctx.getContentResolver().delete(
                    FAV_URI, "uri=?", new String[]{key});
        } catch (Exception ignored) {}
        // 2) broadcast explícito a la Galería
        broadcastFav(ctx, key, fav);
        // 3) archivo compartido con el conjunto completo
        writeSharedFile(ctx, favorites(ctx));
    }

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
    // v57: rojo 20% más claro (8B -> A7) porque se veía muy oscuro
    static final int MENU_TEXT_TURQ = 0xFFA70000;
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


    // v53: videos copiados por PC a Pictures/<carpeta>/<subcarpeta> a
    // veces no quedan indexados en MediaStore.Video (la consulta no
    // excluye subcarpetas: simplemente no existen para MediaStore) y
    // no salían ni en Recientes. Al cargar se pide escaneo de las
    // raíces públicas y al terminar se recarga una vez; además se
    // consulta MediaStore.Files como respaldo (mime/extensión video
    // en Pictures/Movies/DCIM/Download, anidado incluido).
    static Runnable onScanDone;
    private static long lastScanMs = 0;
    static synchronized void scanRoots(Context ctx) {
        long now = System.currentTimeMillis();
        if (now - lastScanMs < 60000) return;
        lastScanMs = now;
        try {
            java.util.List<String> paths = new ArrayList<>();
            for (String d : new String[]{Environment.DIRECTORY_PICTURES,
                    Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_DCIM,
                    Environment.DIRECTORY_DOWNLOADS}) {
                File f = Environment.getExternalStoragePublicDirectory(d);
                if (f != null) paths.add(f.getAbsolutePath());
            }
            final int[] left = {paths.size()};
            android.media.MediaScannerConnection.scanFile(ctx,
                    paths.toArray(new String[0]), null, (path, uri) -> {
                        synchronized (Videos.class) {
                            if (--left[0] <= 0 && onScanDone != null) onScanDone.run();
                        }
                    });
        } catch (Exception ignored) {}
    }
    private static void loadFilesFallback(Context ctx, List<Item> out) {
        java.util.Set<Long> seen = new HashSet<>();
        for (Item it : out) seen.add(it.id);
        String[] proj = {MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.DATE_ADDED,
                MediaStore.Files.FileColumns.RELATIVE_PATH,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.WIDTH,
                MediaStore.Files.FileColumns.HEIGHT};
        String sel = "(" + MediaStore.Files.FileColumns.MEDIA_TYPE + "="
                + MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                + " OR " + MediaStore.Files.FileColumns.MIME_TYPE + " LIKE 'video/%'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.mkv'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.avi'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.wmv'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.flv'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.ts'"
                + " OR " + MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE '%.m4v')"
                + " AND (" + MediaStore.Files.FileColumns.RELATIVE_PATH + " LIKE 'Pictures/%'"
                + " OR " + MediaStore.Files.FileColumns.RELATIVE_PATH + " LIKE 'Movies/%'"
                + " OR " + MediaStore.Files.FileColumns.RELATIVE_PATH + " LIKE 'DCIM/%'"
                + " OR " + MediaStore.Files.FileColumns.RELATIVE_PATH + " LIKE 'Download/%')";
        try {
            android.os.Bundle args = new android.os.Bundle();
            args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, sel);
            args.putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE);
            try (Cursor c = ctx.getContentResolver().query(
                    MediaStore.Files.getContentUri("external"), proj, args, null)) {
                while (c != null && c.moveToNext()) {
                    long id = c.getLong(0);
                    if (seen.contains(id)) continue;
                    Item it = new Item();
                    it.id = id; it.name = nz(c.getString(1));
                    it.title = stripExt(it.name);
                    it.size = c.getLong(2);
                    it.modified = Math.max(c.getLong(3), c.getLong(4));
                    it.path = nz(c.getString(5)); it.mime = nz(c.getString(6));
                    it.width = c.getInt(7); it.height = c.getInt(8);
                    it.folder = folderOf(it.path);
                    it.uriOverride = ContentUris.withAppendedId(
                            MediaStore.Files.getContentUri("external"), id);
                    out.add(it);
                }
            }
        } catch (Exception ignored) {}
    }

    static List<Item> load(Context ctx) {
        scanRoots(ctx); // v53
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
                MediaStore.Video.Media.VOLUME_NAME,
                MediaStore.Video.Media.DATE_ADDED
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
                // v53: copiado por PC conserva fecha vieja; Recientes/Fecha
                // usa la más nueva entre modificado y agregado a MediaStore
                it.modified = Math.max(c.getLong(5), c.getLong(11));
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
        loadFilesFallback(ctx, out); // v53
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
