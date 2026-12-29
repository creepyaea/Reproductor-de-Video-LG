package com.creepyaea.lgvideoplayer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.ActivityInfo;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.graphics.drawable.StateListDrawable;

import java.util.ArrayList;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Reproductor estilo LG: controles pizarra/turquesa, gestos de brillo/volumen. */
public class PlayerActivity extends Activity implements TextureView.SurfaceTextureListener {
    private static final int TEAL = 0xFF0FB5A3;
    private static final int LG_GREEN = 0xFFB7E61E; // verde-amarillo del título/menú Leon
    private static final int BAR_COLOR = 0xFF14D8D8; // turquesa brillante de barras brillo/volumen (fotos)
    // v13: menú ⋮ y familia (Proporción/Subtítulo/Ajustes): fondo verde, letras azules Olde English
    private static final int MENU_GREEN = 0xFF5FBF6B;
    private static final int MENU_GREEN_DARK = 0xFF3E9B4F;
    private static final int MENU_BLUE = 0xFF0A1FCC;
    private static final int MENU_BLUE_SOFT = 0xFF1A35A8;
    static List<String> playlistUris;
    static List<String> playlistTitles;
    private AudioFocusRequest focusRequest;
    private boolean errorShown = false;
    private TextureView texture;
    private MediaPlayer player;
    private Surface surface;
    private List<String> uris = new ArrayList<>();
    private List<String> titles = new ArrayList<>();
    private int index = 0;
    private boolean prepared = false, controlsVisible = true, muted = false;
    private int volBeforeMute = 0;
    private int aspect = 0; // 0 ajustar, 1 llenar, 2 estirar
    private float speed = 1f;
    private static final float[] SPEED_STEPS = {0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f,2.5f,3f};
    private int videoW, videoH;

    private FrameLayout root;
    private LinearLayout topBar, bottomBar;
    private boolean bottomPortrait = true; // v22: panel según orientación
    private int insetL, insetT, insetR, insetB; // v25 insets barras/corte
    private OutlineTextView titleView, centerMsg;
    private TextView timeCur, timeTotal;
    private IconBtn playBtn, starBtn, speakerBtn, shotBtn;
    private TextView speedLabelView;
    private LinearLayout speedRowView; // v27: pastilla de velocidad
    private boolean speedOverlay = false; // v28: arriba a la derecha en AMBAS orientaciones
    private PowerManager.WakeLock wakeLock;
    private boolean wasPlayingBg = false;
    private LevelBar levelBar;
    private SeekBar seek;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private float brightness = -1f;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private android.graphics.Typeface oldeFont() {
        try { return android.graphics.Typeface.createFromAsset(getAssets(), "fonts/OldeEnglish.ttf"); }
        catch (Exception e) { return android.graphics.Typeface.DEFAULT_BOLD; }
    }
    // v34: fuente de las opciones de menú de vuelta a Olde English
    // (Tadeo: "oldondon"), rojo oscuro sin contorno como v33.
    private android.graphics.Typeface gothikFont() {
        return oldeFont();
    }

    /** Texto verde Olde English con contorno rojo muy delgado (v13;
     *  el negro de v12 se veía muy grueso): trazo rojo fino + relleno. */
    private class OutlineTextView extends TextView {
        boolean outline = true;
        int outlineColor = Color.RED;      // v28: configurable por superficie
        float outlineRatio = 0.025f;       // contorno muy delgado
        OutlineTextView() { super(PlayerActivity.this); setLayerType(LAYER_TYPE_SOFTWARE, null); } // v30: trazo real, no acelerado
        @Override protected void onDraw(android.graphics.Canvas c) {
            if (!outline) { super.onDraw(c); return; }
            int fill = getCurrentTextColor();
            android.graphics.Paint paint = getPaint();
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(1f, getTextSize() * outlineRatio));
            paint.setColor(outlineColor);
            super.onDraw(c);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(fill);
            super.onDraw(c);
        }
    }

    private final Runnable ticker = new Runnable() {
        public void run() {
            if (player != null && prepared) {
                try {
                    int pos = player.getCurrentPosition();
                    int dur = player.getDuration();
                    if (dur > 0) {
                        if (seek.getMax() != dur) seek.setMax(dur); // v19: max = duración en ms
                        if (seekHoldTarget >= 0) {
                            seek.setProgress(clamp(seekHoldTarget, 0, dur));
                            timeCur.setText(Videos.fmtTime(clamp(seekHoldTarget, 0, dur)));
                        } else if (!seeking && stepTarget >= 0 && !stepTransition) {
                            // v18: mostrar el destino acumulado, no la
                            // posición vieja mientras el seek va en curso
                            seek.setProgress(clamp(stepTarget, 0, dur));
                            timeCur.setText(Videos.fmtTime(clamp(stepTarget, 0, dur)));
                        } else if (!seeking) {
                            seek.setProgress(pos);
                            timeCur.setText(Videos.fmtTime(pos));
                        }
                        timeTotal.setText(Videos.fmtTime(dur));
                    }
                } catch (Exception ignored) {}
            }
            ui.postDelayed(this, 500);
        }
    };
    private boolean seeking = false;
    // v18: destino acumulado de ◂◂/▸▸. Cada toque suma ±5 s sobre el
    // DESTINO anterior (no sobre getCurrentPosition, que durante un
    // seekTo asíncrono sigue devolviendo la posición vieja y por eso
    // los toques rápidos se perdían / se trababa).
    private int stepTarget = -1;
    private int stepAccumMs = 0;
    private boolean stepTransition = false; // saltando a otro vídeo
    private int startAtMs = -1;      // posición inicial al abrir otro vídeo
    private int startFromEndMs = -1; // o ms antes del final (retroceso)
    private int queuedStepMs = 0; // v33 toques < > mientras prepara: se aplican al preparar, sin mensaje
    private int queuedSeekMs = -1; // destino mientras prepara
    private boolean queuedResumeAfterSeek = false;
    private int seekHoldTarget = -1; // mostrar destino hasta completar el seek
    // v42: resumeAfterSeek = estado deseado al completar NUESTRO seek
    // (true corriendo, false en pausa). Antes varias rutas hacian
    // seekTo encima de un seek todavia en curso (barra en DOWN+UP,
    // < > rapidos, aspecto en pausa, deslizamiento) y en el Redmi el
    // codec se quedaba en un fragmento: los numeros/barra se movian
    // pero el video no. Ahora hay UN solo seek en vuelo; los destinos
    // nuevos se guardan como ultimo pendiente y se aplican al llegar
    // OnSeekComplete. Si ese aviso nunca llega, un watchdog reintenta
    // una vez y despues suelta el estado (nunca queda bloqueado).
    private boolean resumeAfterSeek = false;
    private boolean seekInFlight = false;
    private int pendingSeekTarget = -1;
    private boolean pendingResumeAfterSeek = false;
    private int seekRetryCount = 0;
    // v44 (REPETICION < >): el seek de flechas se hace con el video
    // PAUSADO (si corria) y se reanuda en OnSeekComplete. Buscar con
    // el video corriendo en los codecs del Redmi repetia la escena y
    // el sonido (seek lento a keyframe) y el watchdog reintentaba un
    // segundo seek: se trababa dos veces y despues adelantaba.
    private boolean seekFromStep = false;
    private boolean pendingFromStep = false;
    // Toques rapidos mientras un seek de flechas va en vuelo: solo
    // actualizan el destino pendiente (5 en 5); al aquietarse 180 ms
    // o al completar el seek en vuelo sale UN solo seek final.
    private final Runnable stepSeekFlush = () -> {
        if (pendingSeekTarget >= 0 && pendingFromStep && !seekInFlight) {
            int t = pendingSeekTarget; boolean r = pendingResumeAfterSeek;
            pendingSeekTarget = -1; pendingResumeAfterSeek = false;
            pendingFromStep = false;
            issueSeek(t, r, true);
        }
    };
    private boolean startPausedAfterPrepare = false;
    private int seekBarDownTarget = -1;
    private final Runnable seekWatchdog = () -> {
        if (!seekInFlight || player == null) return;
        seekInFlight = false;
        if (pendingSeekTarget >= 0) {
            int t = pendingSeekTarget; boolean r = pendingResumeAfterSeek;
            boolean fs = pendingFromStep;
            pendingSeekTarget = -1; pendingResumeAfterSeek = false;
            pendingFromStep = false;
            seekRetryCount = 0;
            issueSeek(t, r, fs);
        } else if (!seekFromStep && seekRetryCount < 1 && seekHoldTarget >= 0) {
            // v44: flechas NUNCA reintentan seek (era el segundo
            // trabon); si el aviso se pierde, abajo se reanuda/pausa.
            seekRetryCount++;
            issueSeek(seekHoldTarget, resumeAfterSeek);
        } else {
            boolean r = resumeAfterSeek;
            seekHoldTarget = -1; seeking = false; resumeAfterSeek = false;
            seekFromStep = false;
            try {
                if (r) { player.start(); if (playBtn != null) playBtn.setIcon("pause"); }
                else if (player.isPlaying()) {
                    player.pause(); if (playBtn != null) playBtn.setIcon("play");
                }
            } catch (Exception ignored) {}
        }
    };
    private void clearSeekState() {
        seekInFlight = false;
        pendingSeekTarget = -1; pendingResumeAfterSeek = false;
        seekHoldTarget = -1; seeking = false; resumeAfterSeek = false;
        seekRetryCount = 0; seekBarDownTarget = -1;
        seekFromStep = false; pendingFromStep = false;
        ui.removeCallbacks(seekWatchdog);
        ui.removeCallbacks(stepSeekFlush);
    }
    private int latestSeekTarget() {
        if (pendingSeekTarget >= 0) return pendingSeekTarget;
        if (seekHoldTarget >= 0) return seekHoldTarget;
        if (stepTarget >= 0) return stepTarget;
        return -1;
    }
    private final Runnable clearStep = () -> {
        if (!stepTransition) { stepTarget = -1; stepAccumMs = 0; }
    };
    private long lastStepTapMs = 0;
    // v19 (repetición del fallo v18): SIN debounce. Cada toque hace
    // seekTo AL INSTANTE al destino acumulado; antes se esperaba
    // 220 ms y en el teléfono solo se veía la etiqueta -10/-15/-20
    // sin que el vídeo se moviera al tocar.
    private void seekExact(int targetMs) {
        seekExact(targetMs, resumeAfterSeek || pendingResumeAfterSeek
                || queuedResumeAfterSeek);
    }
    /** v42 (REPETICION seek < > y deslizamiento): ruta unica y simple.
     *  Un solo player.seekTo plano en vuelo; si ya hay uno, se guarda
     *  solo el ULTIMO destino y se aplica en OnSeekComplete. Sin
     *  SEEK_CLOSEST*, sin start() antes de completar y sin descartar
     *  en silencio: si el estado del MediaPlayer ya no admite seek,
     *  se reabre el mismo video en el destino conservando pausa/play. */
    private void seekExact(int targetMs, boolean resume) {
        int t = Math.max(0, targetMs);
        if (player == null) {
            queuedSeekMs = t; queuedResumeAfterSeek = resume;
            seekHoldTarget = t; seeking = true;
            return;
        }
        int dur = 0;
        boolean playing = false;
        try {
            dur = player.getDuration();
            playing = player.isPlaying();
        } catch (Exception ignored) {}
        if (dur <= 0) {
            queuedSeekMs = t; queuedResumeAfterSeek = resume;
            seekHoldTarget = t; seeking = true;
            return;
        }
        prepared = true;
        t = clamp(t, 0, Math.max(0, dur - 1));
        boolean desiredPlaying = resume || playing;
        seekHoldTarget = t; seeking = true;
        if (seekInFlight) {
            pendingSeekTarget = t;
            pendingResumeAfterSeek = desiredPlaying;
            pendingFromStep = false;
            return;
        }
        seekRetryCount = 0;
        issueSeek(t, desiredPlaying);
    }
    private void issueSeek(int t, boolean desiredPlaying) {
        issueSeek(t, desiredPlaying, false);
    }
    private void issueSeek(int t, boolean desiredPlaying, boolean fromStep) {
        if (player == null) {
            queuedSeekMs = t; queuedResumeAfterSeek = desiredPlaying;
            seekHoldTarget = t; seeking = true;
            return;
        }
        seekInFlight = true;
        seekFromStep = fromStep;
        resumeAfterSeek = desiredPlaying;
        seekHoldTarget = t; seeking = true;
        ui.removeCallbacks(seekWatchdog);
        ui.postDelayed(seekWatchdog, 1000);
        try {
            // v44: flechas buscan en pausa para que no se repita la
            // escena/sonido mientras el codec busca el keyframe;
            // OnSeekComplete reanuda si corria.
            if (fromStep && player.isPlaying()) player.pause();
            player.seekTo(t); // plano, directo
        } catch (Exception e) {
            // Estado invalido (p.ej. detenido tras superficie/error):
            // no tragar el fallo; reabrir en el destino.
            clearSeekState();
            startAtMs = t;
            startPausedAfterPrepare = !desiredPlaying;
            if (surface != null && !uris.isEmpty()) startCurrent();
            else { queuedSeekMs = t; queuedResumeAfterSeek = desiredPlaying; }
        }
    }
    /** v44 (REPETICION < >): en v43 cada toque buscaba directo con
     *  el video corriendo y en el Redmi se trababa dos veces,
     *  repetia escena/sonido y despues adelantaba (seek lento a
     *  keyframe + reintento del watchdog). Ahora el primer toque
     *  pausa y busca al instante, reanuda en OnSeekComplete, sin
     *  reintentos; toques rapidos solo acumulan el destino 5 en 5
     *  y sale un unico seek final. Las demas rutas conservan la
     *  cola unica de v42. */
    private void seekStepNow(int targetMs) {
        int t = Math.max(0, targetMs);
        if (player == null) {
            queuedSeekMs = t; seekHoldTarget = t; seeking = true;
            return;
        }
        int dur = 0; boolean playing = false;
        try { dur = player.getDuration(); playing = player.isPlaying(); }
        catch (Exception ignored) {}
        if (dur <= 0) {
            queuedSeekMs = t; seekHoldTarget = t; seeking = true;
            return;
        }
        prepared = true;
        t = clamp(t, 0, Math.max(0, dur - 1));
        boolean desiredPlaying = playing || resumeAfterSeek
                || pendingResumeAfterSeek || queuedResumeAfterSeek;
        seekHoldTarget = t; seeking = true;
        if (seekInFlight) {
            // v44: toque rapido con un seek ya en vuelo: NO emitir
            // otro seekTo encima (eso trababa/repetia). Solo se
            // actualiza el destino acumulado; sale un unico seek
            // final al completar el actual o al aquietarse 180 ms.
            pendingSeekTarget = t;
            pendingResumeAfterSeek = desiredPlaying;
            pendingFromStep = true;
            ui.removeCallbacks(stepSeekFlush);
            ui.postDelayed(stepSeekFlush, 180);
            return;
        }
        // Primer toque: pausa + seek AL INSTANTE (issueSeek pausa
        // antes de buscar si corria) y reanuda en OnSeekComplete.
        seekRetryCount = 0;
        issueSeek(t, desiredPlaying, true);
    }
    private final Runnable hideControls = () -> setControls(false);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersive(); // v16: esconder barras desde que entra al vídeo
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);

        Intent in = getIntent();
        try {
            // v38: la lista que viene en el Intent (album de la Galeria)
            // manda sobre la estatica interna; antes la estatica vieja
            // ganaba y al terminar se detenia / no era el siguiente.
            if (in != null && in.getStringArrayListExtra("uris") != null
                    && !in.getStringArrayListExtra("uris").isEmpty()) {
                uris = in.getStringArrayListExtra("uris");
                titles = in.getStringArrayListExtra("titles");
                index = in.getIntExtra("index", 0);
                playlistUris = new ArrayList<>(uris);
                playlistTitles = titles != null ? new ArrayList<>(titles) : null;
            } else if (playlistUris != null && !playlistUris.isEmpty()
                    && in != null && in.hasExtra("index")) {
                uris = new ArrayList<>(playlistUris);
                titles = playlistTitles != null
                        ? new ArrayList<>(playlistTitles) : new ArrayList<>();
                index = in.getIntExtra("index", 0);
            } else if (in != null && in.getData() != null) {
                uris.add(in.getData().toString());
                titles.add(titleFromUri(in.getData()));
            }
        } catch (Exception e) {
            uris = new ArrayList<>(); titles = new ArrayList<>();
            if (in != null && in.getData() != null) {
                uris.add(in.getData().toString());
                titles.add(titleFromUri(in.getData()));
            }
        }
        if (uris == null) uris = new ArrayList<>();
        index = uris.isEmpty() ? 0 : clamp(index, 0, uris.size() - 1);
        if (titles == null) titles = new ArrayList<>();
        while (titles.size() < uris.size()) titles.add("Vídeo");
        // v28: proporción guardada para TODOS los vídeos (pantalla
        // completa/llenar no se pierde al salir ni al cambiar de vídeo)
        aspect = clamp(getSharedPreferences("prefs", MODE_PRIVATE)
                .getInt("aspect", 0), 0, 2);
        speed = clampF(getSharedPreferences("prefs", MODE_PRIVATE)
                .getFloat("speed", 1f), 0.25f, 3f);
        speed = nearestSpeed(speed);
        try { buildUi(); } catch (Exception e) { showFatal(e); return; }
        // v15: con enableOnBackInvokedCallback hay que registrar el callback,
        // si no onBackPressed no se llama en Android 13+.
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> { savePosition(); finishCube(); });
        applyImmersive();
        int bpct = getSharedPreferences("prefs", MODE_PRIVATE).getInt("brightness_pct", 66);
        applyBrightness(bpct / 100f, false);
        ui.post(ticker);
        if (uris.isEmpty()) showError("No se recibió ningún vídeo para reproducir.", null);
    }

    private String titleFromUri(Uri u) {
        // v12: nombre real del archivo, no el título/fecha de metadatos.
        try (android.database.Cursor c = getContentResolver().query(u,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return Videos.stripExt(n);
            }
        } catch (Exception ignored) {}
        String s = u.getLastPathSegment();
        return s == null ? "Vídeo" : Videos.stripExt(s);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    /** v28: opciones de menú en Gothik Steel, turquesa con contorno
     *  negro muy delgado, sobre fondo verde/azul rey/rosa. */
    private TextView menuText(String s, int sp, int color) {
        OutlineTextView t = new OutlineTextView();
        t.setText(s); t.setTextSize(sp);
        t.setTextColor(Videos.MENU_TEXT_TURQ);
        t.outlineColor = Videos.MENU_OUTLINE_RED;
        t.outlineRatio = 0f; // v33 rojo oscuro sin contorno
        t.setTypeface(gothikFont());
        t.setPadding(dp(6), dp(2), dp(6), dp(2)); // v30 que no se recorte el contorno
        return t;
    }

    /** Diálogo de la familia del menú ⋮ (v13): fondo verde completo,
     *  letras azules Olde English grandes. checked >= 0 marca opción
     *  única con ●; checked == -1, lista simple. */
    private void menuDialog(String title, String[] items, int checked,
                            java.util.function.IntConsumer onPick) {
        // v27: cada opción que se abre cambia el fondo en ciclo
        // verde -> azul rey -> rosa
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(bg);
        if (title != null) {
            TextView head = menuText(title, 34, fg);
            head.setBackgroundColor(Videos.shade(bg, 0.78f));
            head.setPadding(dp(22), dp(16), dp(22), dp(16));
            box.addView(head, new LinearLayout.LayoutParams(-1, -2));
        }
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(Videos.shade(bg, 0.78f));
                box.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
            }
            final int which = i;
            String label = checked >= 0
                    ? (i == checked ? "\u25CF  " : "\u25CB  ") + items[i]
                    : items[i];
            TextView row = menuText(label, 32, fg);
            row.setPadding(dp(22), dp(14), dp(22), dp(14));
            row.setClickable(true);
            pressEffect(row); // v18 efecto sumir
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
            row.setTag(which);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.addView(box);
        AlertDialog d = new AlertDialog.Builder(this).setView(scroll).create();
        for (int i = 0; i < box.getChildCount(); i++) {
            View v = box.getChildAt(i);
            if (v.getTag() instanceof Integer) {
                final int which = (Integer) v.getTag();
                v.setOnClickListener(x -> { d.dismiss(); onPick.accept(which); });
            }
        }
        d.show();
        if (d.getWindow() != null)
            d.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
    }

    /** v27: recolorea un diálogo ya construido al color del ciclo. */
    private void recolorTree(View v, int bg, int fg) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(Videos.MENU_TEXT_TURQ); // v31 negro
            tv.setTypeface(gothikFont());           // v28 Gothik Steel
            if (tv instanceof OutlineTextView) {
                ((OutlineTextView) tv).outlineRatio = 0f; // v33 sin contorno
            } else {
                // contorno turquesa vía sombra fina
                tv.setShadowLayer(0, 0, 0, 0); // v33 sin contorno/sombra
                float px = tv.getTextSize();
                if (px > 0 && tv.getTag() == null)
                    tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px * 1.18f);
            }
        }
        if (v instanceof Button) v.setBackgroundColor(Videos.shade(bg, 0.78f));
        if (v.getClass() == View.class) v.setBackgroundColor(Videos.shade(bg, 0.78f)); // divisores
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (g instanceof LinearLayout || g instanceof ScrollView)
                g.setBackgroundColor(bg);
            for (int i = 0; i < g.getChildCount(); i++)
                recolorTree(g.getChildAt(i), bg, fg);
        }
    }

    /** v27: diálogo simple con fondo en ciclo verde/azul rey/rosa. */
    private void showColored(AlertDialog d) {
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
            recolorTree(d.getWindow().getDecorView(), bg, fg);
        }
    }

    /** v18: efecto de presionar/sumir el botón: se encoge a 0.92 y se
     *  oscurece al tocar, regresa al soltar/cancelar. Devuelve false en
     *  el touch para no robar el click ni la presión larga. */
    static void pressEffect(View v) {
        if (v == null) return;
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().cancel();
                    view.animate().scaleX(0.92f).scaleY(0.92f)
                            .setDuration(70).start();
                    view.setAlpha(0.75f);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(110).start();
                    view.setAlpha(1f);
                    break;
            }
            return false;
        });
    }

    private TextView btn(String glyph, View.OnClickListener click) {
        TextView t = text(glyph, 22, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setOnClickListener(click);
        pressEffect(t);
        return t;
    }

    private TextView circleBtn(String glyph, int sizeDp, int sp, View.OnClickListener click) {
        TextView t = text(glyph, sp, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0x33000000);
        bg.setStroke(dp(2), Color.WHITE);
        t.setBackground(bg);
        t.setOnClickListener(click);
        pressEffect(t);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return t;
    }


    /** Botón con icono dibujado como en las fotos del Leon (círculo blanco fino, glifo blanco). */
    private class IconBtn extends ImageView {
        String type;
        boolean circle, filled;
        int tint = Color.WHITE;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        IconBtn(String type, boolean circle, OnClickListener click) {
            super(PlayerActivity.this);
            this.type = type; this.circle = circle;
            setOnClickListener(click);
            setClickable(true);
            setScaleType(ScaleType.FIT_CENTER);
            int pad = dp(6);
            setPadding(pad, pad, pad, pad);
            applyBitmapIcon();
        }
        void setIcon(String t) { type = t; applyBitmapIcon(); invalidate(); }
        /**
         * v9: controles centrales PLANOS dibujados en canvas (sin bitmap, sin brillo,
         * sin halo, sin capas encimadas): ◂◂ morado sólido, ▶/❚❚ azul sólido,
         * ▸▸ rosa sólido. Al presionar solo aclara el mismo color.
         * El resto (bocina, menú, compartir) sigue con los iconos del usuario;
         * captura usa su icono 🖼️ con blancos transparentes.
         */
        private boolean isCenterControl() {
            return type.equals("play") || type.equals("pause")
                    || type.equals("prev") || type.equals("next");
        }
        private void applyBitmapIcon() {
            if (isCenterControl() || type.equals("star") || type.equals("aspect")
                    || type.equals("rotate")) {
                setImageDrawable(null); // se dibuja plano en onDraw
                setAlpha(1f);
                return;
            }
            int normal = 0;
            switch (type) {
                case "speaker": case "mute": normal = R.drawable.ic_speaker; break;
                case "dots": normal = R.drawable.ic_menu; break;
                case "share": normal = R.drawable.ic_share; break;
                case "shot": normal = R.drawable.ic_screenshot; break;
            }
            if (normal == 0) { setImageDrawable(null); return; }
            setImageResource(normal);
            if (type.equals("mute")) setAlpha(0.45f); else setAlpha(1f);
        }
        /** v18: sumir al presionar (0.92 + oscurecer), soltar regresa.
         *  Va en onTouchEvent para convivir con el OnTouchListener de
         *  repetición de ◂◂/▸▸, que devuelve false. */
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    animate().cancel();
                    animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start();
                    if (!type.equals("mute")) setAlpha(0.75f);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    animate().cancel();
                    animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    setAlpha(type.equals("mute") ? 0.45f : 1f);
                    break;
            }
            return super.onTouchEvent(e);
        }
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate(); // repinta el color plano al presionar/soltar
        }
        /** Color plano del control central; presionado = mismo color más claro. */
        private int centerColor() {
            boolean pressed = isPressed();
            switch (type) {
                case "prev": return pressed ? 0xFFC77DFF : 0xFF9B30FF; // morado
                case "next": return pressed ? 0xFFFF8FC7 : 0xFFFF4FA3; // rosa
                default:     return pressed ? 0xFF64B5F6 : 0xFF1E88E5; // azul play/pausa
            }
        }
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w/2f, cy = h/2f;
            // v6: sin círculos ni colores encimados, icono limpio
            super.onDraw(c);
            if (!isCenterControl() && !type.equals("star") && !type.equals("aspect")
                && !type.equals("rotate")) return;
            float r = Math.min(w,h)/2f - dp(2);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(isCenterControl() ? centerColor() : tint);
            paint.setStrokeWidth(Math.max(2f, dp(2)));
            float u = Math.min(w,h)/100f; // unidad
            if (isCenterControl()) u *= 1.8f; // v17 símbolos < || > mucho más grandes
            Path path = new Path();
            switch (type) {
                case "play":
                    path.moveTo(cx-11*u, cy-16*u); path.lineTo(cx-11*u, cy+16*u);
                    path.lineTo(cx+17*u, cy); path.close(); c.drawPath(path, paint); break;
                case "pause":
                    c.drawRect(cx-13*u, cy-15*u, cx-4*u, cy+15*u, paint);
                    c.drawRect(cx+4*u, cy-15*u, cx+13*u, cy+15*u, paint); break;
                case "prev": case "next": {
                    float dir = type.equals("prev") ? -1 : 1;
                    for (int i=0;i<2;i++) {
                        float ox = cx + (i==0?-9:9)*u;
                        path.reset();
                        path.moveTo(ox-dir*9*u, cy-13*u); path.lineTo(ox-dir*9*u, cy+13*u);
                        path.lineTo(ox+dir*11*u, cy); path.close(); c.drawPath(path, paint);
                    }
                    break; }
                case "aspect": {
                    paint.setStyle(Paint.Style.STROKE);
                    float a=17*u, b=12*u, l=9*u;
                    float[][] pts={{cx-a,cy-b,1,1},{cx+a,cy-b,-1,1},{cx-a,cy+b,1,-1},{cx+a,cy+b,-1,-1}};
                    for (float[] q: pts) {
                        c.drawLine(q[0], q[1], q[0]+q[2]*l, q[1], paint);
                        c.drawLine(q[0], q[1], q[0], q[1]+q[3]*l, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    c.drawRect(cx-9*u, cy-5*u, cx+9*u, cy+5*u, paint);
                    break; }
                case "rotate": {
                    // v29: girar pantalla como la foto (rectángulo con
                    // flechas), rojo neón brilloso con halo.
                    float rw = 20*u, rh = 13*u;
                    for (int pass = -1; pass < 2; pass++) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        // v30: contorno negro delgado detrás del rojo neón
                        paint.setStrokeWidth(pass == -1 ? Math.max(5f, dp(5))
                                : pass == 0 ? Math.max(4f, dp(4)) : Math.max(2f, dp(2)));
                        paint.setColor(pass == -1 ? 0xFF000000
                                : pass == 0 ? 0x66FF073A : 0xFFFF1744);
                        c.save();
                        c.rotate(-24f, cx, cy);
                        c.drawRect(cx-rw, cy-rh, cx+rw, cy+rh, paint);
                        c.restore();
                        // flechas curvas arriba-derecha y abajo-izquierda
                        android.graphics.RectF arc = new android.graphics.RectF(
                                cx-24*u, cy-24*u, cx+24*u, cy+24*u);
                        c.drawArc(arc, -95, 70, false, paint);
                        c.drawArc(arc, 85, 70, false, paint);
                        Path ah = new Path();
                        float ax = cx+22*u, ay = cy-10*u;
                        ah.moveTo(ax, ay); ah.lineTo(ax-9*u, ay-1*u);
                        ah.lineTo(ax-3*u, ay+8*u); ah.close();
                        paint.setStyle(Paint.Style.FILL);
                        c.drawPath(ah, paint);
                        Path ah2 = new Path();
                        float bx = cx-22*u, by = cy+10*u;
                        ah2.moveTo(bx, by); ah2.lineTo(bx+9*u, by+1*u);
                        ah2.lineTo(bx+3*u, by-8*u); ah2.close();
                        c.drawPath(ah2, paint);
                    }
                    paint.setStrokeCap(Paint.Cap.BUTT);
                    break; }
                case "star": {
                    for (int i=0;i<10;i++) {
                        double ang = -Math.PI/2 + i*Math.PI/5;
                        float rad = (i%2==0?26:11)*u;
                        float x = cx+(float)Math.cos(ang)*rad, y = cy+(float)Math.sin(ang)*rad;
                        if (i==0) path.moveTo(x,y); else path.lineTo(x,y);
                    }
                    path.close(); c.drawPath(path, paint); break; }
                case "dots":
                    for (int i=-1;i<=1;i++) c.drawCircle(cx, cy+i*16*u, 4.5f*u, paint);
                    break;
                case "speaker": case "mute": {
                    path.moveTo(cx-20*u, cy-6*u); path.lineTo(cx-10*u, cy-6*u);
                    path.lineTo(cx+2*u, cy-16*u); path.lineTo(cx+2*u, cy+16*u);
                    path.lineTo(cx-10*u, cy+6*u); path.lineTo(cx-20*u, cy+6*u);
                    path.close(); c.drawPath(path, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    if (type.equals("speaker")) {
                        android.graphics.RectF arc = new android.graphics.RectF(cx-2*u, cy-13*u, cx+16*u, cy+13*u);
                        c.drawArc(arc, -55, 110, false, paint);
                        android.graphics.RectF arc2 = new android.graphics.RectF(cx-6*u, cy-20*u, cx+24*u, cy+20*u);
                        c.drawArc(arc2, -55, 110, false, paint);
                    } else {
                        c.drawLine(cx+8*u, cy-9*u, cx+22*u, cy+9*u, paint);
                        c.drawLine(cx+22*u, cy-9*u, cx+8*u, cy+9*u, paint);
                    }
                    break; }
            }
        }
    }

    /** Barra vertical delgada turquesa con icono blanco arriba (brillo izq. / volumen der.). */
    private class LevelBar extends View {
        float level = 0.5f;
        String icon = "sun";
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        LevelBar() { super(PlayerActivity.this); setVisibility(View.GONE); }
        void show(String ic, float lv) {
            icon = ic; level = clampF(lv, 0f, 1f);
            if (root != null && root.getHeight() > 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
                boolean portrait = root.getHeight() > root.getWidth();
                // v8: parado (vertical) barra más corta y delgada, proporcional
                lp.height = Math.round(root.getHeight() * (portrait ? 0.32f : 0.45f));
                lp.width = dp(portrait ? 36 : 52); // v26: barras de nivel un poco más anchas
                setLayoutParams(lp);
            }
            setVisibility(View.VISIBLE); invalidate();
            ui.removeCallbacks(hideBar);
            ui.postDelayed(hideBar, 1200);
        }
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f;
            float top = dp(36), bottom = getHeight() - dp(6);
            // sin panel de fondo: pista gris, relleno turquesa brillante (fotos)
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeWidth(Math.max(dp(5), getWidth() / 6f)); // v26: trazo más ancho
            paint.setColor(0xFF5A5A5A);
            c.drawLine(cx, top, cx, bottom, paint);
            paint.setColor(BAR_COLOR);
            float y = bottom - level * (bottom - top);
            c.drawLine(cx, y, cx, bottom, paint);
            // icono blanco pequeño arriba
            paint.setColor(Color.WHITE);
            float iy = dp(16), u = Math.max(dp(1), getWidth() / 44f); // icono proporcional al ancho (v26)
            if (icon.equals("sun")) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.5f, dp(1)));
                c.drawCircle(cx, iy, 5*u, paint);
                for (int i=0;i<8;i++) {
                    double a = i*Math.PI/4;
                    c.drawLine(cx+(float)Math.cos(a)*8*u, iy+(float)Math.sin(a)*8*u,
                            cx+(float)Math.cos(a)*11*u, iy+(float)Math.sin(a)*11*u, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            } else {
                Path sp = new Path();
                sp.moveTo(cx-9*u, iy-3*u); sp.lineTo(cx-4*u, iy-3*u);
                sp.lineTo(cx+2*u, iy-8*u); sp.lineTo(cx+2*u, iy+8*u);
                sp.lineTo(cx-4*u, iy+3*u); sp.lineTo(cx-9*u, iy+3*u); sp.close();
                c.drawPath(sp, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.5f, dp(1)));
                c.drawArc(new android.graphics.RectF(cx, iy-7*u, cx+11*u, iy+7*u), -55, 110, false, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }
    private final Runnable hideBar = () -> { if (levelBar != null) levelBar.setVisibility(View.GONE); };

    /** v23: toquito en zonas VACÍAS de un panel (la zona roja inferior
     *  o la barra superior) esconde/muestra la interfaz con fundido,
     *  igual que tocar el vídeo. Los botones, la barra de reproducción
     *  y la velocidad consumen su propio toque antes y nunca llegan
     *  aquí, así que siguen actuando normal. Arrastres y presión
     *  larga no alternan. */
    private void attachPanelTapToggle(View panel) {
        attachPanelTapToggle(panel, false);
    }

    /** v26: en la zona roja (panel inferior), deslizar vertical
     *  también sube/baja brillo (izquierda) o volumen (derecha),
     *  reactivado a petición; el toquito sigue escondiendo la
     *  interfaz y los botones/barra/velocidad consumen su toque. */
    private void attachPanelTapToggle(View panel, boolean levelGesture) {
        panel.setClickable(true);
        panel.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy, startBright; long downAt;
            int startVol;
            boolean decided, vertical;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getX(); sy = e.getY();
                        downAt = System.currentTimeMillis();
                        decided = false; vertical = false;
                        startBright = brightness < 0 ? 0.66f : brightness;
                        startVol = audio != null
                                ? audio.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!levelGesture) return true;
                        float dx = e.getX() - sx, dy = e.getY() - sy;
                        if (!decided && (Math.abs(dx) > dp(24) || Math.abs(dy) > dp(24))) {
                            decided = true;
                            vertical = Math.abs(dy) > Math.abs(dx);
                        }
                        if (decided && vertical
                                && getSharedPreferences("prefs", MODE_PRIVATE)
                                        .getBoolean("gestures", true)) {
                            // Lado según dónde empezó el dedo en pantalla
                            int[] loc = new int[2];
                            v.getLocationOnScreen(loc);
                            applyLevelGesture(loc[0] + sx, dy, startBright, startVol);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!decided
                                && Math.abs(e.getX() - sx) < dp(14)
                                && Math.abs(e.getY() - sy) < dp(14)
                                && System.currentTimeMillis() - downAt < 350) {
                            setControls(!controlsVisible);
                        }
                        scheduleHide();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return true;
            }
        });
    }

    /** v26: brillo (mitad izquierda) / volumen (mitad derecha) por
     *  deslizamiento vertical, compartido por el vídeo y la zona roja. */
    private void applyLevelGesture(float startScreenX, float dy,
                                   float startBright, int startVol) {
        if (root == null || levelBar == null || audio == null) return;
        float frac = -dy / Math.max(1, root.getHeight());
        FrameLayout.LayoutParams lp2 =
                (FrameLayout.LayoutParams) levelBar.getLayoutParams();
        if (startScreenX < root.getWidth() / 2f) {
            brightness = clampF(startBright + frac, 0.01f, 1f);
            applyBrightness(brightness, true);
            lp2.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            lp2.leftMargin = insetL + dp(14); lp2.rightMargin = 0;
            levelBar.setLayoutParams(lp2);
            levelBar.show("sun", brightness);
        } else {
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int vol = clamp(Math.round(startVol + frac * max), 0, max);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0);
            muted = vol == 0;
            if (speakerBtn != null) speakerBtn.setIcon(muted ? "mute" : "speaker");
            lp2.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            lp2.rightMargin = insetR + dp(14); lp2.leftMargin = 0;
            levelBar.setLayoutParams(lp2);
            levelBar.show("speaker", max == 0 ? 0 : vol / (float) max);
        }
    }

    /** v29: botón de girar pantalla: alterna vertical/horizontal
     *  fijando la orientación pedida (la actividad no se recrea por
     *  configChanges; onConfigurationChanged rearma el panel). */
    private void toggleOrientation() {
        if (isPortrait()) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            flash("Horizontal");
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
            flash("Vertical");
        }
        scheduleHide();
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false); // v40: la bola de la barra sobresale sobre el panel

        texture = new TextureView(this);
        texture.setSurfaceTextureListener(this);
        root.addView(texture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        centerMsg = new OutlineTextView();
        centerMsg.setText(""); centerMsg.setTextSize(18);
        centerMsg.setTextColor(Color.WHITE); centerMsg.outline = false;
        centerMsg.setGravity(Gravity.CENTER);
        centerMsg.setTypeface(oldeFont());
        centerMsg.setBackgroundColor(0x66000000);
        centerMsg.setPadding(dp(18), dp(10), dp(18), dp(10));
        centerMsg.setVisibility(View.GONE);
        FrameLayout.LayoutParams cm = new FrameLayout.LayoutParams(-2, -2);
        cm.gravity = Gravity.CENTER;
        root.addView(centerMsg, cm);

        // Barra superior transparente: ★ título verde ... captura ⋮
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(0), dp(2), dp(0), dp(2)); // v31 pegado a la orilla
        attachPanelTapToggle(topBar); // v23: tocar zona vacía esconde/muestra
        starBtn = new IconBtn("star", false, v -> toggleFavorite());
        starBtn.tint = 0xFF9E9E9E; // estrella gris como en la foto
        topBar.addView(starBtn, new LinearLayout.LayoutParams(dp(44), dp(44))); // v24 estrella más grande a petición
        titleView = new OutlineTextView();
        titleView.setText(""); titleView.setTextSize(34); // v17 título verde mucho más grande
        titleView.setTextColor(LG_GREEN); titleView.outline = false; // v37 verde sin contorno
        titleView.setPadding(dp(0), dp(2), dp(2), dp(2)); // v31 título pegado a la estrella/orilla
        titleView.setTypeface(oldeFont());
        titleView.setMaxLines(1);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1f));
        // v29: girar pantalla, rojo neón, justo a un lado del ⋮ azul
        IconBtn rotateBtn = new IconBtn("rotate", false, v -> toggleOrientation());
        rotateBtn.setContentDescription("Girar pantalla");
        rotateBtn.setClickable(true); rotateBtn.setFocusable(true);
        topBar.addView(rotateBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
        IconBtn menuBtn = new IconBtn("dots", false, this::showMenu);
        menuBtn.setContentDescription("Ajustes y opciones");
        menuBtn.setClickable(true); menuBtn.setFocusable(true);
        topBar.addView(menuBtn, new LinearLayout.LayoutParams(dp(52), dp(52))); // v19: botón ⋮ (3 líneas) más grande, a petición; título con peso 1 no se encima
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, -2);
        tp.gravity = Gravity.TOP;
        tp.topMargin = dp(0); // v31 pegado arriba/orilla
        root.addView(topBar, tp);

        // v6: sin botón de proporción aquí; en su lugar va la captura (screenshot)
        shotBtn = new IconBtn("shot", false, v -> captureFrame());
        shotBtn.setContentDescription("Captura de pantalla del vídeo");
        // v16: captura ARRIBA de la barra de reproducción, visible a la
        // izquierda (antes quedaba escondida tras el panel inferior).
        // El margen exacto se ajusta con la altura real del panel en
        // positionShot(), al medir y al cambiar los insets.
        FrameLayout.LayoutParams ab = new FrameLayout.LayoutParams(dp(44), dp(44));
        ab.gravity = Gravity.START | Gravity.BOTTOM;
        ab.leftMargin = dp(2); // v31 pegado a la orilla
        ab.bottomMargin = dp(150);
        root.addView(shotBtn, ab);
        applyShotVisibility();

        // Barra inferior translúcida
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackgroundColor(0x4D8B0000); // v15: rojo oscuro 30% alpha bajo la línea
        bottomBar.setPadding(dp(0), dp(0), dp(0), dp(2)); // v31 pegado a la orilla, ver applyBarInsets
        bottomBar.setClipChildren(false); bottomBar.setClipToPadding(false); // v40 la linea va en la orilla superior del panel, sin franja roja arriba; horizontalmente nada sobresale (margenes 0)

        buildBottomContents(isPortrait()); // v22

        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2);
        bp.gravity = Gravity.BOTTOM;
        root.addView(bottomBar, bp);
        // v15: como la Galería, solo desaparece la barra de estado; la de
        // navegación queda visible y el panel inferior se apoya sobre ella.
        shotBtn.bringToFront();
        shotBtn.setElevation(dp(8));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            // v25: la navegación puede ir abajo (vertical) o a un lado
            // (horizontal, foto de Tadeo tapando el + de velocidad).
            // Se reservan insets de barras del sistema + corte de
            // pantalla en TODOS los lados para que nada quede tapado.
            android.graphics.Insets _bars = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            int[] bars = new int[]{_bars.left, _bars.top, _bars.right, _bars.bottom};
            insetL = bars[0]; insetT = bars[1];
            insetR = bars[2]; insetB = bars[3];
            applyBarInsets();
            root.post(this::positionShot);
            return in;
        });
        root.post(this::positionShot);

        levelBar = new LevelBar();
        FrameLayout.LayoutParams lb = new FrameLayout.LayoutParams(dp(40), dp(220));
        lb.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        lb.leftMargin = dp(14);
        root.addView(levelBar, lb);
        root.post(() -> {
            FrameLayout.LayoutParams lp3 = (FrameLayout.LayoutParams) levelBar.getLayoutParams();
            lp3.height = Math.round(root.getHeight() * (root.getHeight() > root.getWidth() ? 0.32f : 0.45f));
            levelBar.setLayoutParams(lp3);
        });

        applyBarInsets(); // v25: levelBar ya existe
        levelBar.setClickable(false); levelBar.setFocusable(false); // v22: nunca roba toques a los botones
        centerMsg.setClickable(false); centerMsg.setFocusable(false);
        bottomBar.bringToFront(); topBar.bringToFront(); shotBtn.bringToFront();

        // Toque en cualquier parte del vídeo (fuera de botones) esconde/muestra la interfaz.
        // v41: Tadeo pidió dejar el deslizamiento COMO ESTABA ANTES
        // de v40 ("ya quedó peor, se para el video al deslizar,
        // déjalo como estaba antes"). Se revierte el gesto a la
        // implementación de v39 (scrubber v36): coordenadas locales,
        // umbral diagonal, destino incremental proporcional a
        // distancia y velocidad del dedo, vista previa sin seekTo
        // durante el arrastre y un solo seek al soltar reanudando
        // si corría. Se conserva el arreglo de seekExact de v39
        // (seek plano como < >, sin descartar en silencio) y se
        // quita la verificación/reintento de v40.
        texture.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY, lastX, startBright;
            long downTime;
            int startVol, startPos, scrubTarget;
            boolean horizontal = false, decided = false;
            boolean scrubbing = false, wasPlayingScrub = false;
            boolean aboveSeek = false;
            android.view.VelocityTracker velocity = null;
            public boolean onTouch(View v, MotionEvent e) {
                SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
                if (velocity == null) velocity = android.view.VelocityTracker.obtain();
                velocity.addMovement(e);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (v.getParent() != null)
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        downTime = System.currentTimeMillis();
                        scrubbing = false; wasPlayingScrub = false;
                        startX = lastX = e.getX(); startY = e.getY();
                        decided = false; horizontal = false;
                        aboveSeek = seek == null || !controlsVisible
                                || e.getRawY() < seekTopOnScreen();
                        startBright = brightness < 0 ? 0.66f : brightness;
                        startVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                        // v42: si un seek sigue en curso, partir de su
                        // destino, no de la posicion vieja del codec.
                        startPos = latestSeekTarget() >= 0 ? latestSeekTarget()
                                : player != null ? safePosition()
                                : (seek != null ? seek.getProgress() : 0);
                        scrubTarget = startPos;
                        break;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getX() - startX;
                        float dy = e.getY() - startY;
                        if (!decided && (Math.abs(dx) > dp(12) || Math.abs(dy) > dp(12))) {
                            if (Math.abs(dx) > Math.abs(dy) * 1.15f) {
                                decided = true; horizontal = true;
                            } else if (Math.abs(dy) > Math.abs(dx) * 1.15f) {
                                decided = true; horizontal = false;
                            }
                        }
                        if (!decided) break;
                        if (horizontal) {
                            if (!scrubbing) {
                                scrubbing = true;
                                seeking = true;
                                stepTarget = -1; stepAccumMs = 0;
                                ui.removeCallbacks(clearStep);
                                try {
                                    wasPlayingScrub = player != null && prepared
                                            && player.isPlaying();
                                    if (wasPlayingScrub) {
                                        player.pause();
                                        if (playBtn != null) playBtn.setIcon("play");
                                    }
                                } catch (Exception ignored) { wasPlayingScrub = false; }
                                lastX = e.getX();
                            }
                            int dur = scrubDuration();
                            if (dur > 0) {
                                // v39: incremental, proporcional a la
                                // distancia y a la velocidad del dedo
                                // (lento ~40dp = 1s, rápido hasta x4).
                                velocity.computeCurrentVelocity(1000);
                                float vx = Math.abs(velocity.getXVelocity());
                                float factor = 1f + Math.min(3f, vx / 1800f);
                                float stepX = e.getX() - lastX;
                                lastX = e.getX();
                                scrubTarget = clamp(scrubTarget
                                        + Math.round(stepX / Math.max(1f, dp(40))
                                                * 1000f * factor),
                                        0, Math.max(0, dur - 1));
                                pendingSeek = scrubTarget;
                                seeking = true;
                                if (seek != null) {
                                    if (seek.getMax() != dur) seek.setMax(dur);
                                    seek.setProgress(scrubTarget);
                                }
                                if (timeCur != null)
                                    timeCur.setText(Videos.fmtTime(scrubTarget));
                                flashBig(Videos.fmtTime(scrubTarget));
                                // Sin seekTo aqui: un solo seek al soltar.
                            }
                        } else if (aboveSeek && p.getBoolean("gestures", true)) {
                            float[] loc = new float[2];
                            int[] xy = new int[2];
                            v.getLocationOnScreen(xy);
                            applyLevelGesture(xy[0] + startX, dy, startBright, startVol);
                        }
                        break;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                        float dx = e.getX() - startX;
                        float dy = e.getY() - startY;
                        if (scrubbing && up && pendingSeek >= 0) {
                            // v42: un solo seek por la ruta unica; el
                            // play se reanuda en OnSeekComplete (o el
                            // watchdog), nunca start() antes de tiempo.
                            seekExact(pendingSeek, wasPlayingScrub);
                            if (seek != null) seek.setProgress(pendingSeek);
                            if (timeCur != null)
                                timeCur.setText(Videos.fmtTime(pendingSeek));
                            if (playBtn != null)
                                playBtn.setIcon(wasPlayingScrub ? "pause" : "play");
                        } else if (scrubbing) {
                            if (seek != null) seek.setProgress(startPos);
                            if (timeCur != null)
                                timeCur.setText(Videos.fmtTime(startPos));
                            if (wasPlayingScrub && player != null) {
                                try {
                                    player.start();
                                    if (playBtn != null) playBtn.setIcon("pause");
                                } catch (Exception ignored) {}
                            }
                        } else if (up && !decided
                                && Math.abs(dx) < dp(14) && Math.abs(dy) < dp(14)
                                && System.currentTimeMillis() - downTime < 350) {
                            setControls(!controlsVisible);
                        }
                        if (seekHoldTarget < 0 && !seekInFlight) seeking = false;
                        scrubbing = false; wasPlayingScrub = false;
                        pendingSeek = -1;
                        if (velocity != null) { velocity.recycle(); velocity = null; }
                        if (v.getParent() != null)
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        scheduleHide();
                        break;
                    }
                }
                return true;
            }
            private int safePosition() {
                try { return Math.max(0, player.getCurrentPosition()); }
                catch (Exception ex) { return seek != null ? seek.getProgress() : 0; }
            }
            private int scrubDuration() {
                try {
                    if (player != null && player.getDuration() > 0)
                        return player.getDuration();
                } catch (Exception ignored) {}
                return seek != null ? seek.getMax() : 0;
            }
        });

        setContentView(root);
        // v16: entrada tipo cubo (giro 3D en Y desde el borde izquierdo)
        root.setCameraDistance(dp(1400));
        root.setPivotX(0);
        root.setPivotY(Math.max(1, getResources().getDisplayMetrics().heightPixels) / 2f);
        root.setRotationY(-55f);
        root.setAlpha(0.35f);
        root.animate().rotationY(0f).alpha(1f).setDuration(380)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .start();
        updateTitle();
        scheduleHide();
    }

    private boolean isPortrait() {
        int o = getResources().getConfiguration().orientation;
        if (o == Configuration.ORIENTATION_LANDSCAPE) return false;
        if (o == Configuration.ORIENTATION_PORTRAIT) return true;
        return getResources().getDisplayMetrics().heightPixels
                >= getResources().getDisplayMetrics().widthPixels;
    }

    /** v22: al girar, el manifiesto trae configChanges, así que la
     *  actividad NO se recrea: posición, velocidad, favorito y estado
     *  se conservan; solo se rearma el panel inferior. */
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean portrait = newConfig.orientation != Configuration.ORIENTATION_LANDSCAPE;
        if (bottomBar != null && portrait != bottomPortrait) {
            buildBottomContents(portrait);
        }
        applyImmersive();
        if (root != null) root.requestApplyInsets(); // v25
        if (root != null) root.post(() -> {
            applyBarInsets();
            positionShot();
            if (levelBar != null) {
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) levelBar.getLayoutParams();
                lp.height = Math.round(root.getHeight() * (portrait ? 0.32f : 0.45f));
                levelBar.setLayoutParams(lp);
            }
            applyAspect();
        });
    }

    /** v22: panel inferior según orientación.
     *  Vertical (v20/v21): tiempos, velocidad ARRIBA centrada y
     *  < || > repartidos en tres celdas iguales.
     *  Horizontal (como antes de v20): una fila con tiempo actual +
     *  bocina a la izquierda, < || > agrupados en el centro y, a la
     *  derecha, tiempo total con la velocidad − 1.0x + abajo. */
    private void buildBottomContents(boolean portrait) {
        // Conservar estado visible al rearmar por rotación.
        int oldMax = seek != null ? seek.getMax() : 0;
        int oldProgress = seek != null ? seek.getProgress() : 0;
        String oldCur = timeCur != null ? timeCur.getText().toString() : "00:00";
        String oldTotal = timeTotal != null ? timeTotal.getText().toString() : "00:00";
        String oldPlayIcon = playBtn != null ? playBtn.type : "play";
        bottomPortrait = portrait;
        if (speedRowView != null && speedRowView.getParent() instanceof ViewGroup)
            ((ViewGroup) speedRowView.getParent()).removeView(speedRowView);
        speedOverlay = false;
        bottomBar.removeAllViews();
        // v23: tocar la zona roja vacía esconde la interfaz (antes el
        // panel solo consumía el toque y no pasaba nada).
        attachPanelTapToggle(bottomBar, true); // v26: deslizar en zona roja = brillo/volumen

        seek = new SeekBar(this);
        // v42: izquierda horizontal como v41 (padding 0, no tocar);
        // derecha vuelve como antes de v41: padding 13dp para que la
        // linea termine antes de la navegacion y la bola se vea entera.
        seek.setPadding(dp(portrait ? 13 : 0), dp(portrait ? 11 : 13), dp(13), dp(portrait ? 11 : 13));
        seek.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        seek.setSplitTrack(false);
        seek.setThumbOffset(dp(portrait ? 13 : 0)); // v41 horizontal a la esquina
        GradientDrawable track = new GradientDrawable();
        track.setColor(0xFFFFEB3B); // restante amarillo
        track.setCornerRadius(dp(1));
        track.setSize(-1, dp(6)); // v40 6dp
        GradientDrawable prog = new GradientDrawable();
        prog.setColor(0xFFFF8A80); // reproducido rojo claro
        prog.setCornerRadius(dp(1));
        prog.setSize(-1, dp(6)); // v40 misma altura y misma linea que el amarillo, sin capa desalineada
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{
                track, new ClipDrawable(prog, Gravity.START, ClipDrawable.HORIZONTAL)});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        layers.setLayerInset(0, 0, 0, 0, 0);
        layers.setLayerInset(1, 0, 0, 0, 0);
        seek.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFF2ECC71); // bola verde
        thumb.setSize(dp(26), dp(26));
        seek.setThumb(thumb);
        if (oldMax > 0) seek.setMax(oldMax);
        seek.setProgress(oldProgress);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!portrait && sb.getMax() > 0) {
                    // v42: a la izquierda offset 0 exacto como v41;
                    // hacia la derecha crece a media bola (13dp) para
                    // que al final la bola quede completa antes de la
                    // navegacion, como antes de v41.
                    sb.setThumbOffset(Math.round(dp(13)
                            * Math.max(0f, Math.min(1f, (float) p / sb.getMax()))));
                }
                if (fromUser && timeCur != null) timeCur.setText(Videos.fmtTime(p));
            }
            public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            public void onStopTrackingTouch(SeekBar sb) { seeking = false; }
        });
        seek.setProgress(oldProgress); // v42 aplica thumbOffset inicial
        // v19: toque/arrastre en la barra = tiempo EXACTO señalado.
        seek.setOnTouchListener((v, e) -> {
            if (player == null) return true;
            int dur = 0;
            try { dur = player.getDuration(); } catch (Exception ignored) {}
            if (dur <= 0) return true;
            if (seek.getMax() != dur) seek.setMax(dur);
            float usable = Math.max(1f, v.getWidth() - v.getPaddingLeft() - v.getPaddingRight());
            float frac = (e.getX() - v.getPaddingLeft()) / usable;
            frac = Math.max(0f, Math.min(1f, frac));
            int target = Math.round(frac * dur);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    seeking = true;
                    stepTarget = -1; stepAccumMs = 0; ui.removeCallbacks(clearStep);
                    seekBarDownTarget = target;
                    seek.setProgress(target);
                    timeCur.setText(Videos.fmtTime(target));
                    seekExact(target);
                    break;
                case MotionEvent.ACTION_MOVE:
                    seek.setProgress(target);
                    timeCur.setText(Videos.fmtTime(target));
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    seek.setProgress(target);
                    timeCur.setText(Videos.fmtTime(target));
                    // v42: no repetir el mismo seek en UP tras DOWN;
                    // ese segundo seekTo sobre el primero en curso
                    // podia dejar el codec en el fragmento anterior.
                    if (target != seekBarDownTarget) seekExact(target);
                    seekBarDownTarget = -1;
                    if (seekHoldTarget < 0 && !seekInFlight) seeking = false;
                    scheduleHide();
                    break;
            }
            return true;
        });
        // v28 vertical: panel rojo más chico/bajo para no estorbar el vídeo
        LinearLayout.LayoutParams seekLp =
                new LinearLayout.LayoutParams(-1, dp(portrait ? 28 : 32)); // v40 alto para bola 26dp + linea 6dp
        seekLp.leftMargin = 0; // sin sobresalir a la izquierda del panel
        // v40: el centro de la linea (y de la bola) queda EXACTO en la
        // orilla superior del panel rojo: ya no hay franja roja arriba
        // de la linea amarilla. Una sola linea alineada rojo/amarillo.
        seekLp.topMargin = -dp(portrait ? 14 : 16);
        bottomBar.addView(seek, seekLp);

        timeCur = text(oldCur, 14, Color.WHITE);
        speakerBtn = new IconBtn(muted ? "mute" : "speaker", false, v -> toggleMute());
        timeTotal = text(oldTotal, 14, Color.WHITE);
        timeTotal.setGravity(Gravity.END);

        // v29 velocidad como la foto: círculos transparentes/oscuros
        // −  x1.0  +, sin pastilla pistache. Izquierda (−) contorno
        // verde neón brilloso, derecha (+) naranja neón brilloso (v30),
        // etiqueta blanca.
        LinearLayout speedRow = new LinearLayout(this);
        speedRowView = speedRow;
        speedRow.setGravity(Gravity.CENTER);
        speedRow.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        TextView minus = text("−", 26, Color.WHITE);
        minus.setGravity(Gravity.CENTER);
        GradientDrawable minusBg = new GradientDrawable();
        minusBg.setShape(GradientDrawable.OVAL);
        minusBg.setColor(0x66000000);
        minusBg.setStroke(dp(2), 0xFF39FF14); // verde neón brilloso
        minus.setBackground(minusBg);
        minus.setContentDescription("Bajar velocidad");
        minus.setOnClickListener(v -> changeSpeed(-1));
        pressEffect(minus);
        speedRow.addView(minus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        speedLabelView = text(speedText(), 18, Color.WHITE);
        speedLabelView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        speedLabelView.setGravity(Gravity.CENTER);
        speedLabelView.setShadowLayer(3f, 0, 0, Color.BLACK);
        speedLabelView.setOnClickListener(v -> speedDialog());
        pressEffect(speedLabelView);
        speedRow.addView(speedLabelView, new LinearLayout.LayoutParams(dp(60), dp(44)));
        TextView plus = text("+", 26, Color.WHITE);
        plus.setGravity(Gravity.CENTER);
        GradientDrawable plusBg = new GradientDrawable();
        plusBg.setShape(GradientDrawable.OVAL);
        plusBg.setColor(0x66000000);
        plusBg.setStroke(dp(2), 0xFFFF7A00); // v30 naranja neón brilloso (antes amarillo)
        plus.setBackground(plusBg);
        plus.setContentDescription("Subir velocidad");
        plus.setOnClickListener(v -> changeSpeed(1));
        pressEffect(plus);
        speedRow.addView(plus, new LinearLayout.LayoutParams(dp(44), dp(44)));

        IconBtn prevBtn = new IconBtn("prev", true, v -> seekStep(-5000));
        prevBtn.setContentDescription("Retroceder 5 segundos");
        attachRepeat(prevBtn, -5000);
        playBtn = new IconBtn("play", true, v -> togglePlay());
        playBtn.setIcon(oldPlayIcon);
        IconBtn nextBtn = new IconBtn("next", true, v -> seekStep(5000));
        nextBtn.setContentDescription("Adelantar 5 segundos");
        attachRepeat(nextBtn, 5000);

        if (portrait) {
            // Vertical v27: velocidad ARRIBA de la barra de nivel, a la
            // DERECHA, del lado contrario del botón screenshot (izquierda).
            // Ya no va dentro del panel estorbando sobre los controles.
            // Horizontal NO se mueve nada (rama else, como v22-v26).
            LinearLayout timesRow = new LinearLayout(this);
            timesRow.setGravity(Gravity.CENTER_VERTICAL);
            timesRow.addView(timeCur, new LinearLayout.LayoutParams(dp(52), -2));
            timesRow.addView(speakerBtn, new LinearLayout.LayoutParams(dp(40), dp(28)));
            timesRow.addView(text("", 10, Color.WHITE),
                    new LinearLayout.LayoutParams(0, 1, 1f));
            timesRow.addView(timeTotal, new LinearLayout.LayoutParams(dp(52), -2));
            bottomBar.addView(timesRow, new LinearLayout.LayoutParams(-1, -2));

            speedOverlay = true;
            speedRow.setClickable(true);
            speedRow.setElevation(dp(8));
            FrameLayout.LayoutParams speedLp =
                    new FrameLayout.LayoutParams(dp(152), dp(44));
            speedLp.gravity = Gravity.END | Gravity.BOTTOM;
            speedLp.rightMargin = isPortrait() ? insetR + dp(2) : 0; // v32 esquina en horizontal
            speedLp.bottomMargin = dp(150); // se ajusta en positionShot()
            if (root != null) root.addView(speedRow, speedLp);
            speedRow.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);

            LinearLayout controls = new LinearLayout(this);
            controls.setGravity(Gravity.CENTER);
            controls.setClickable(false);
            LinearLayout prevCell = new LinearLayout(this);
            prevCell.setGravity(Gravity.CENTER); prevCell.setClickable(false);
            prevCell.addView(prevBtn, new LinearLayout.LayoutParams(dp(60), dp(60)));
            controls.addView(prevCell, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout playCell = new LinearLayout(this);
            playCell.setGravity(Gravity.CENTER); playCell.setClickable(false);
            playCell.addView(playBtn, new LinearLayout.LayoutParams(dp(70), dp(70)));
            controls.addView(playCell, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout nextCell = new LinearLayout(this);
            nextCell.setGravity(Gravity.CENTER); nextCell.setClickable(false);
            nextCell.addView(nextBtn, new LinearLayout.LayoutParams(dp(60), dp(60)));
            controls.addView(nextCell, new LinearLayout.LayoutParams(0, -2, 1f));
            bottomBar.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        } else {
            // Horizontal, como antes de v20: izquierda tiempos/bocina,
            // centro < || > agrupados, derecha total + velocidad abajo.
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(false);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            left.setClickable(false);
            left.addView(timeCur, new LinearLayout.LayoutParams(dp(52), -2));
            left.addView(speakerBtn, new LinearLayout.LayoutParams(dp(44), dp(36)));
            row.addView(left, new LinearLayout.LayoutParams(dp(96), -2));

            LinearLayout controls = new LinearLayout(this);
            controls.setGravity(Gravity.CENTER);
            controls.setClickable(false);
            LinearLayout.LayoutParams prevLp =
                    new LinearLayout.LayoutParams(dp(72), dp(72));
            prevLp.rightMargin = dp(18);
            controls.addView(prevBtn, prevLp);
            controls.addView(playBtn, new LinearLayout.LayoutParams(dp(84), dp(84)));
            LinearLayout.LayoutParams nextLp =
                    new LinearLayout.LayoutParams(dp(72), dp(72));
            nextLp.leftMargin = dp(18);
            controls.addView(nextBtn, nextLp);
            row.addView(controls, new LinearLayout.LayoutParams(0, -2, 1f));

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            right.setClickable(false);
            LinearLayout.LayoutParams totalLp =
                    new LinearLayout.LayoutParams(dp(96), -2);
            totalLp.gravity = Gravity.END;
            right.addView(timeTotal, totalLp);
            row.addView(right, new LinearLayout.LayoutParams(dp(96), -2));
            // v28 horizontal igual que vertical: velocidad arriba de la
            // barra, a la DERECHA, enfrente del screenshot (izquierda)
            speedOverlay = true;
            speedRow.setClickable(true);
            speedRow.setElevation(dp(8));
            FrameLayout.LayoutParams speedLp =
                    new FrameLayout.LayoutParams(dp(152), dp(44));
            speedLp.gravity = Gravity.END | Gravity.BOTTOM;
            speedLp.rightMargin = isPortrait() ? insetR + dp(2) : 0; // v32 esquina en horizontal
            speedLp.bottomMargin = dp(120); // se ajusta en positionShot()
            if (root != null) root.addView(speedRow, speedLp);
            speedRow.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);

            bottomBar.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }

        bottomBar.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
        bottomBar.setAlpha(controlsVisible ? 1f : 0f);
        bottomBar.bringToFront();
        if (shotBtn != null) shotBtn.bringToFront();
        if (speedOverlay && speedRowView != null) speedRowView.bringToFront();
        if (root != null) root.post(this::positionShot);
    }

    /** v16: deja la captura justo arriba del panel/barra de reproducción. */
    /** v25: adapta espacios a la barra de navegación/corte en
     *  cualquier lado y orientación. */
    private void applyBarInsets() {
        // v26: pegado a la navegación — solo el inset exacto + 2dp
        // de respiro (antes +14dp dejaba un hueco visible junto a la
        // barra de reproducción en horizontal), sin quedar tapado.
        // v31: pegado a la orilla del celular — solo el inset exacto
        // de navegación/corte (para que nada quede tapado), sin margen
        // extra: estrella/título a la izquierda y barra de orilla a
        // orilla con el amarillo extendido hasta el borde.
        // v32: SOLO horizontal — estrella/título/barra/captura a la
        // esquina, pegados a la orilla (sin reservar inset lateral;
        // el amarillo llega al borde). Vertical sin cambio (v31).
        boolean land = !isPortrait();
        if (bottomBar != null) bottomBar.setPadding(
                insetL, dp(0), insetR, insetB + dp(2)); // v33 insets v31, barra no tapa derecha
        // v34: el ⋮/girar de la derecha no quedan tapados por la
        // navegación en ninguna orientación: inset derecho siempre.
        if (topBar != null) topBar.setPadding(
                land ? 0 : insetL, land ? 0 : insetT + dp(2),
                insetR + dp(2), dp(2));
        if (seek != null && seek.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            // v34: la barra amarilla se extiende SOLO hasta la orilla
            // izquierda (margen negativo = inset izquierdo del panel);
            // el lado derecho queda exactamente como v33.
            LinearLayout.LayoutParams sk =
                    (LinearLayout.LayoutParams) seek.getLayoutParams();
            // v42: izquierda horizontal EXACTA como v41 (margen
            // -insetL, linea a la orilla; no tocar). Derecha como
            // antes de v41: sin margen negativo, la linea termina
            // antes del inset de navegacion (padding derecho 13dp
            // del SeekBar) y, si el inset es menor que media bola,
            // la bola se alinea progresivamente (thumbOffset 0 a la
            // izquierda, 13dp a la derecha) para verse completa.
            sk.leftMargin = land ? -insetL : 0;
            sk.rightMargin = 0;
            seek.setLayoutParams(sk);
        }
        if (shotBtn != null) {
            FrameLayout.LayoutParams ab =
                    (FrameLayout.LayoutParams) shotBtn.getLayoutParams();
            ab.leftMargin = land ? 0 : insetL + dp(2); // v32 esquina en horizontal
            shotBtn.setLayoutParams(ab);
        }
        if (speedOverlay && speedRowView != null
                && speedRowView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams sp =
                    (FrameLayout.LayoutParams) speedRowView.getLayoutParams();
            sp.rightMargin = insetR + dp(2); // v33 velocidad no tapada por navegación
            speedRowView.setLayoutParams(sp);
        }
        if (levelBar != null) {
            FrameLayout.LayoutParams lb =
                    (FrameLayout.LayoutParams) levelBar.getLayoutParams();
            // nivel a la izquierda o derecha según gesto; margen seguro
            lb.leftMargin = insetL + dp(14);
            lb.rightMargin = insetR + dp(14);
            levelBar.setLayoutParams(lb);
        }
    }
    private void positionShot() {
        if (bottomBar == null) return;
        int h = bottomBar.getHeight();
        if (h <= 0) h = dp(140);
        if (shotBtn != null) {
            FrameLayout.LayoutParams ab =
                    (FrameLayout.LayoutParams) shotBtn.getLayoutParams();
            ab.bottomMargin = h + dp(8); // arriba de la barra, izquierda
            shotBtn.setLayoutParams(ab);
            shotBtn.bringToFront();
        }
        // v28 ambas orientaciones: velocidad arriba de la barra, a la derecha,
        // a la misma altura que la captura del lado contrario.
        if (speedOverlay && speedRowView != null
                && speedRowView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams sp =
                    (FrameLayout.LayoutParams) speedRowView.getLayoutParams();
            sp.bottomMargin = h + dp(8);
            sp.rightMargin = insetR + dp(2); // v33 velocidad no tapada por navegación
            speedRowView.setLayoutParams(sp);
            speedRowView.bringToFront();
        }
    }
    private int seekTopOnScreen() {
        int[] loc = new int[2];
        seek.getLocationOnScreen(loc);
        return loc[1];
    }
    private boolean finishingCube = false;
    /** v16: salida tipo cubo al regresar a la lista. */
    private void finishCube() {
        if (finishingCube) return;
        finishingCube = true;
        if (root == null) { finish(); return; }
        root.setCameraDistance(dp(1400));
        root.setPivotX(root.getWidth());
        root.setPivotY(root.getHeight() / 2f);
        root.animate().rotationY(55f).alpha(0.3f).setDuration(320)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(this::finish).start();
    }
    private int pendingSeek = -1;
    private int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private float clampF(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private void flash(String msg) {
        centerMsg.outline = false;
        centerMsg.setText(msg);
        centerMsg.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideFlash);
        ui.postDelayed(hideFlash, 900);
    }
    private final Runnable hideFlash = () -> centerMsg.setVisibility(View.GONE);

    private final Runnable hideBig = () -> {
        centerMsg.setVisibility(View.GONE);
        centerMsg.outline = false;
        centerMsg.setTextSize(18);
        centerMsg.setTextColor(Color.WHITE);
        centerMsg.setBackgroundColor(0x66000000);
    };
    private void flashBig(String msg) {
        centerMsg.outline = false; // v37: números verdes sin contorno, como antes
        centerMsg.setText(msg);
        centerMsg.setTypeface(oldeFont());
        centerMsg.setTextSize(76);
        centerMsg.setTextColor(LG_GREEN);
        centerMsg.setBackgroundColor(0x00000000);
        centerMsg.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideFlash);
        ui.removeCallbacks(hideBig);
        ui.postDelayed(hideBig, 900);
    }

    private boolean isFavorite() {
        if (uris.isEmpty()) return false;
        return getSharedPreferences("prefs", MODE_PRIVATE)
                .getBoolean("fav_" + uris.get(index).hashCode(), false);
    }
    private void toggleFavorite() {
        if (uris.isEmpty()) return;
        boolean fav = !isFavorite();
        getSharedPreferences("prefs", MODE_PRIVATE).edit()
                .putBoolean("fav_" + uris.get(index).hashCode(), fav).apply();
        updateTitle();
        flash(fav ? "Añadido a favoritos" : "Quitado de favoritos");
    }
    private void toggleMute() {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (!muted) {
            volBeforeMute = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            muted = true;
        } else {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                    volBeforeMute > 0 ? volBeforeMute : max / 2, 0);
            muted = false;
        }
        speakerBtn.setIcon(muted ? "mute" : "speaker");
        FrameLayout.LayoutParams lp2 = (FrameLayout.LayoutParams) levelBar.getLayoutParams();
        lp2.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        lp2.rightMargin = insetR + dp(14); lp2.leftMargin = 0;
        levelBar.setLayoutParams(lp2);
        levelBar.show("speaker",
                max == 0 ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max);
    }

    private void updateTitle() {
        if (index >= 0 && index < titles.size()) titleView.setText(titles.get(index));
        if (starBtn != null) {
            boolean fav = isFavorite();
            starBtn.tint = fav ? LG_GREEN : 0xFF9E9E9E;
            starBtn.invalidate();
        }
    }

    private void setControls(boolean show) {
        controlsVisible = show;
        // v35: SOLO vertical baja/sube más rápido; horizontal igual (250ms)
        final int fadeMs = isPortrait() ? 120 : 250;
        syncNavBarWithControls(); // v24: tocar muestra SOLO la barra de navegación
        View[] bars = speedOverlay
                ? new View[]{topBar, bottomBar, shotBtn, speedRowView}
                : new View[]{topBar, bottomBar, shotBtn};
        for (View bar : bars) {
            if (bar == null) continue;
            bar.animate().cancel();
            if (show) {
                if (bar == shotBtn) applyShotVisibility();
                else bar.setVisibility(View.VISIBLE);
                if (bar == speedRowView) positionShot();
                if (bar.getVisibility() == View.VISIBLE) {
                    bar.setAlpha(0f);
                    bar.animate().alpha(1f).setDuration(fadeMs).start();
                }
            } else {
                final View b = bar;
                b.animate().alpha(0f).setDuration(fadeMs)
                        .withEndAction(() -> { if (!controlsVisible) b.setVisibility(View.GONE); })
                        .start();
            }
        }
        if (show) scheduleHide();
        else ui.removeCallbacks(hideControls);
    }

    private void scheduleHide() {
        ui.removeCallbacks(hideControls);
        if (controlsVisible) ui.postDelayed(hideControls, 3500);
    }

    private void applyBrightness(float value, boolean persist) {
        brightness = clampF(value, 0.01f, 1f);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = brightness;
        getWindow().setAttributes(lp);
        if (persist) getSharedPreferences("prefs", MODE_PRIVATE).edit()
                .putInt("brightness_pct", Math.round(brightness * 100)).apply();
    }

    private void applyShotVisibility() {
        if (shotBtn == null) return;
        boolean on = getSharedPreferences("prefs", MODE_PRIVATE)
                .getBoolean("screenshot_btn", true);
        shotBtn.setVisibility(on && controlsVisible ? View.VISIBLE : View.GONE);
    }

    // ---- MediaPlayer ----
    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        surface = new Surface(st);
        if (player != null && prepared) {
            // Volvemos de pantalla bloqueada / segundo plano: reenganchar superficie
            try { player.setSurface(surface); } catch (Exception ignored) {}
            applyAspect();
            if (wasPlayingBg && !seekInFlight) {
                player.start(); playBtn.setIcon("pause");
            } else if (wasPlayingBg) {
                resumeAfterSeek = true;
                if (pendingSeekTarget >= 0) pendingResumeAfterSeek = true;
            }
            wasPlayingBg = false;
        } else {
            startCurrent();
        }
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { applyAspect(); }
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        savePosition();
        boolean bg = getSharedPreferences("prefs", MODE_PRIVATE)
                .getBoolean("bg_play", false);
        if (bg && player != null && prepared) {
            // Reproducir con pantalla bloqueada: sigue el audio sin superficie
            wasPlayingBg = player.isPlaying();
            try { player.setSurface(null); } catch (Exception ignored) {}
            surface = null;
        } else {
            releasePlayer();
        }
        return true;
    }
    public void onSurfaceTextureUpdated(SurfaceTexture st) {}

    private void startCurrent() {
        if (uris.isEmpty() || surface == null) return;
        index = clamp(index, 0, uris.size() - 1);
        updateTitle();
        releasePlayer(); // v42 limpia seek en vuelo/pendiente del anterior
        if (!stepTransition) { stepTarget = -1; stepAccumMs = 0; }
        prepared = false;
        player = new MediaPlayer();
        try {
            player.setSurface(surface);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            requestAudioFocus();
            player.setDataSource(this, Uri.parse(uris.get(index)));
            player.setOnPreparedListener(mp -> {
              try {
                prepared = true;
                if (seek != null && mp.getDuration() > 0) seek.setMax(mp.getDuration());
                videoW = mp.getVideoWidth();
                videoH = mp.getVideoHeight();
                applyAspect();
                // v42: UN solo seek inicial. Antes reanudar posicion,
                // toques encolados y deslizamiento encolado podian
                // emitir varios seekTo seguidos en onPrepared y dejar
                // el codec trabado en un fragmento.
                int initialTarget = -1;
                boolean desiredPlaying = !startPausedAfterPrepare;
                SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
                if (startAtMs >= 0) {
                    int t = startAtMs; startAtMs = -1;
                    if (t >= mp.getDuration() && index < uris.size() - 1) {
                        stepTarget = t - mp.getDuration();
                        stepTransition = true;
                        ui.post(() -> step(1));
                    } else {
                        initialTarget = clamp(t, 0,
                                Math.max(0, mp.getDuration() - 500));
                        stepTarget = -1; stepAccumMs = 0; stepTransition = false;
                    }
                } else if (startFromEndMs >= 0) {
                    initialTarget = Math.max(0, mp.getDuration() - startFromEndMs);
                    startFromEndMs = -1;
                    stepTarget = -1; stepAccumMs = 0; stepTransition = false;
                } else if (p.getBoolean("resume", true)) {
                    int pos = p.getInt("pos_" + uris.get(index).hashCode(), 0);
                    if (pos > 3000 && pos < mp.getDuration() - 5000)
                        initialTarget = pos;
                }
                try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed)); }
                catch (Exception ignored) {}
                if (queuedStepMs != 0) {
                    int q = queuedStepMs; queuedStepMs = 0;
                    int base = initialTarget >= 0 ? initialTarget
                            : mp.getCurrentPosition();
                    initialTarget = clamp(base + q, 0,
                            Math.max(0, mp.getDuration() - 1));
                    stepTarget = initialTarget;
                }
                if (queuedSeekMs >= 0) {
                    initialTarget = clamp(queuedSeekMs, 0,
                            Math.max(0, mp.getDuration() - 1));
                    queuedSeekMs = -1;
                    desiredPlaying = queuedResumeAfterSeek || desiredPlaying;
                    queuedResumeAfterSeek = false;
                }
                boolean deferStart = false;
                if (initialTarget >= 0) {
                    seekRetryCount = 0;
                    issueSeek(initialTarget, desiredPlaying);
                    if (mp != player) return; // reapertura por estado invalido
                    deferStart = seekInFlight;
                    if (seek != null) seek.setProgress(initialTarget);
                    if (timeCur != null)
                        timeCur.setText(Videos.fmtTime(initialTarget));
                }
                stepTransition = false;
                if (deferStart) {
                    // OnSeekComplete/watchdog aplica play o pausa.
                    playBtn.setIcon(resumeAfterSeek ? "pause" : "play");
                } else if (startPausedAfterPrepare) {
                    playBtn.setIcon("play");
                } else {
                    mp.start();
                    playBtn.setIcon("pause");
                }
                startPausedAfterPrepare = false;
                rememberRecent();
              } catch (Exception e) { showError("No se pudo iniciar el vídeo.", e); }
            });
            player.setOnSeekCompleteListener(mp -> {
                if (mp != player) return; // callback de un video anterior
                // v44: un solo seek en vuelo; el completado se acepta
                // tal cual (aunque el keyframe caiga a >1.5 s del
                // destino) y se reanuda de inmediato, sin esperar
                // watchdog ni reintentar: eso era el doble trabon.
                boolean ours = seekInFlight;
                seekInFlight = false;
                seekFromStep = false;
                ui.removeCallbacks(seekWatchdog);
                if (pendingSeekTarget >= 0) {
                    int t = pendingSeekTarget;
                    boolean r = pendingResumeAfterSeek;
                    boolean fs = pendingFromStep;
                    pendingSeekTarget = -1; pendingResumeAfterSeek = false;
                    pendingFromStep = false;
                    ui.removeCallbacks(stepSeekFlush);
                    seekRetryCount = 0;
                    issueSeek(t, r, fs);
                    return;
                }
                if (ours) {
                    boolean r = resumeAfterSeek;
                    seekHoldTarget = -1; seeking = false; resumeAfterSeek = false;
                    try {
                        if (r) { mp.start(); if (playBtn != null) playBtn.setIcon("pause"); }
                        else {
                            if (mp.isPlaying()) mp.pause();
                            if (playBtn != null) playBtn.setIcon("play");
                        }
                    } catch (Exception ignored) {}
                }
                if (!stepTransition
                        && System.currentTimeMillis() - lastStepTapMs > 700) {
                    stepTarget = -1; stepAccumMs = 0;
                    ui.removeCallbacks(clearStep);
                }
            });
            player.setOnCompletionListener(mp -> {
                if (mp != player) return;
                clearSeekState();
                stepTarget = -1; stepAccumMs = 0;
                clearPosition();
                SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
                int after = p.getInt("after_play", 0); // 0 siguiente, 1 repetir, 2 detener
                boolean autoClose = p.getBoolean("auto_close", false);
                if (after == 1) {
                    seekExact(0, true); playBtn.setIcon("pause");
                } else if (after == 0 && index < uris.size() - 1) {
                    step(1);
                } else if (autoClose) {
                    finish();
                } else {
                    playBtn.setIcon("play");
                    setControls(true);
                }
            });
            player.setOnErrorListener((mp, what, extra) -> {
                prepared = false;
                clearSeekState();
                stepTransition = false; stepTarget = -1; stepAccumMs = 0;
                showError("Este vídeo no se puede reproducir en esta app "
                        + "(formato o códec no compatible). Código " + what + "/" + extra + ".",
                        null);
                return true;
            });
            player.prepareAsync();
        } catch (Exception e) {
            showError("No se pudo abrir el vídeo.", e);
        }
    }

    private void releasePlayer() {
        clearSeekState(); // v42 ningun pendiente sobrevive al video
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
            prepared = false;
        }
    }

    private void rememberRecent() {
        SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
        String id = idFromUri(uris.get(index));
        if (id == null) return;
        List<String> rec = new ArrayList<>();
        rec.add(id);
        String old = p.getString("recents", "");
        if (!old.isEmpty()) {
            for (String s : old.split(",")) {
                if (!s.equals(id) && rec.size() < 30) rec.add(s);
            }
        }
        p.edit().putString("recents", String.join(",", rec)).apply();
    }

    private String idFromUri(String uri) {
        try {
            String last = Uri.parse(uri).getLastPathSegment();
            if (last != null && last.matches("\\d+")) return last;
        } catch (Exception ignored) {}
        return null;
    }

    private void savePosition() {
        if (player == null || !prepared || uris.isEmpty()) return;
        try {
            int pos = player.getCurrentPosition();
            getSharedPreferences("prefs", MODE_PRIVATE).edit()
                    .putInt("pos_" + uris.get(index).hashCode(), pos).apply();
        } catch (Exception ignored) {}
    }

    private void clearPosition() {
        if (uris.isEmpty()) return;
        getSharedPreferences("prefs", MODE_PRIVATE).edit()
                .remove("pos_" + uris.get(index).hashCode()).apply();
    }

    private void togglePlay() {
        if (player == null || !prepared) return;
        if (seekInFlight) {
            // v42: cambiar el estado deseado sin start/pause encima
            // del seek en curso; se aplica al completar.
            boolean desired = !(pendingSeekTarget >= 0
                    ? pendingResumeAfterSeek : resumeAfterSeek);
            resumeAfterSeek = desired;
            if (pendingSeekTarget >= 0) pendingResumeAfterSeek = desired;
            playBtn.setIcon(desired ? "pause" : "play");
            if (!desired) savePosition();
            scheduleHide();
            return;
        }
        if (player.isPlaying()) {
            player.pause();
            playBtn.setIcon("play");
            savePosition();
        } else {
            player.start();
            playBtn.setIcon("pause");
        }
        scheduleHide();
    }

    private void jump(int deltaMs) {
        if (player == null || !prepared) return;
        int target = clamp(player.getCurrentPosition() + deltaMs, 0, player.getDuration());
        seekExact(target);
    }

    /** Doble flecha v19: cada toque suma ±5 s ACUMULADOS sobre el
     *  destino anterior y el seekTo se hace AL INSTANTE en cada
     *  toque (sin el debounce de 220 ms de v18, que en el teléfono
     *  solo mostraba -10/-15/-20 sin mover el vídeo: repetición). Si al adelantar se pasa del final, salta
     *  al vídeo siguiente (con el excedente como posición inicial);
     *  si al retroceder se pasa del inicio, va al vídeo anterior
     *  cerca de su final. En el último/primer vídeo se queda en el
     *  final/inicio. La presión larga repite y también acumula. */
    private void seekStep(int deltaMs) {
        if (uris.isEmpty()) return;
        // Toques mientras carga el vídeo siguiente/anterior: seguir
        // acumulando sobre el destino ya calculado.
        // v33 (REPETICIÓN): sin mensaje "Cargando…" ni etiqueta ±s.
        // Si aún prepara o salta de vídeo, el toque se acumula y se
        // aplica en onPrepared; si el reproductor ya existe se intenta
        // leer duración/posición aunque el flag prepared haya quedado
        // en false (p.ej. tras error de superficie/aspecto).
        boolean ready = player != null && prepared;
        if (!ready && player != null) {
            try { ready = player.getDuration() > 0; if (ready) prepared = true; }
            catch (Exception ignored) {}
        }
        if (stepTransition || !ready) {
            if (stepTransition && stepTarget >= 0) {
                stepTarget = Math.max(0, stepTarget + deltaMs);
                if (startAtMs >= 0) startAtMs = stepTarget;
                else queuedStepMs += deltaMs;
            } else {
                queuedStepMs += deltaMs;
                if (player == null && surface != null && !uris.isEmpty())
                    startCurrent();
            }
            scheduleHide();
            return;
        }
        int dur = 0;
        try { dur = player.getDuration(); } catch (Exception ignored) {}
        if (dur <= 0) { queuedStepMs += deltaMs; scheduleHide(); return; }
        int latest = latestSeekTarget();
        int base = latest >= 0 ? latest : player.getCurrentPosition();
        int target = base + deltaMs;
        stepAccumMs += deltaMs;
        ui.removeCallbacks(clearStep);
        lastStepTapMs = System.currentTimeMillis();
        if (target >= dur) {
            if (index < uris.size() - 1) {
                int excess = target - dur;
                stepTarget = excess;
                startAtMs = excess;
                stepTransition = true;
                savePosition();
                index++;
                startCurrent();
                setControls(true);
                scheduleHide();
                return;
            }
            target = dur; // último vídeo: quedarse al final
        } else if (target < 0) {
            if (index > 0) {
                int beforeStart = -target;
                stepTarget = 0;
                startFromEndMs = beforeStart;
                stepTransition = true;
                savePosition();
                index--;
                startCurrent();
                setControls(true);
                scheduleHide();
                return;
            }
            target = 0; // primer vídeo: quedarse al inicio
        }
        stepTarget = target;
        seek.setProgress(target);
        timeCur.setText(Videos.fmtTime(target));
        // v44: primer toque pausa+seek al instante y reanuda al
        // completar; toques rapidos acumulan 5 en 5 sin seeks
        // encimados (seekStepNow).
        seekStepNow(target);
        ui.postDelayed(clearStep, 1200); // respaldo para limpiar acumulado
        scheduleHide();
    }
    /** v22 (REPETICIÓN v18/v19/v21): ◂◂/▸▸ actúan en ACTION_DOWN,
     *  al instante, sin depender de que el click se dispare al soltar
     *  (en el teléfono el click no llegaba y no se movía nada).
     *  El toque se consume aquí, se impide que el padre lo intercepte
     *  y la presión larga repite cada 350 ms tras 450 ms. El efecto
     *  de sumirse se hace aquí porque el listener sustituye a
     *  IconBtn.onTouchEvent. El OnClickListener queda solo como
     *  respaldo de accesibilidad (no se dispara con el toque). */
    private void attachRepeat(View btn, int deltaMs) {
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnLongClickListener(null);
        final Runnable[] rep = new Runnable[1];
        btn.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (v.getParent() != null)
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    v.setPressed(true);
                    v.animate().cancel();
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start();
                    v.setAlpha(0.75f);
                    seekStep(deltaMs); // AL INSTANTE, al tocar
                    rep[0] = new Runnable() {
                        public void run() {
                            seekStep(deltaMs);
                            ui.postDelayed(this, 350);
                        }
                    };
                    ui.postDelayed(rep[0], 450);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (rep[0] != null) { ui.removeCallbacks(rep[0]); rep[0] = null; }
                    if (v.getParent() != null)
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                    v.setPressed(false);
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    v.setAlpha(1f);
                    return true;
                default:
                    return true; // MOVE etc.: el botón conserva el toque
            }
        });
    }
    private String speedText() {
        // v29 formato de la foto: x1.0
        return "x" + String.format(Locale.US, "%.2f", speed)
                .replaceAll("0$", "").replaceAll("\\.$", ".0");
    }
    private float nearestSpeed(float v) {
        float best = SPEED_STEPS[0];
        for (float step : SPEED_STEPS)
            if (Math.abs(step - v) < Math.abs(best - v)) best = step;
        return best;
    }
    private void changeSpeed(int dir) {
        int idx = 0;
        for (int i = 0; i < SPEED_STEPS.length; i++)
            if (SPEED_STEPS[i] == nearestSpeed(speed)) idx = i;
        float nv = SPEED_STEPS[clamp(idx + dir, 0, SPEED_STEPS.length - 1)];
        if (nv == speed) { flash(speedText()); return; }
        speed = nv;
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putFloat("speed", speed).apply();
        if (speedLabelView != null) speedLabelView.setText(speedText());
        applySpeed();
        flash("Velocidad " + speedText());
        scheduleHide();
    }
    private void applySpeed() {
        if (player == null || !prepared) return;
        try {
            boolean wasPlaying = player.isPlaying();
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            // v42: con un seek en curso no pause() encima; el estado
            // deseado se aplica en OnSeekComplete.
            if (!wasPlaying && !seekInFlight) player.pause();
        } catch (Exception e) {
            Toast.makeText(this, "Este vídeo no admite cambiar la velocidad",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void step(int dir) {
        if (!stepTransition) { stepTarget = -1; stepAccumMs = 0; }
        int next = index + dir;
        if (next < 0 || next >= uris.size()) {
            Toast.makeText(this, dir > 0 ? "No hay más vídeos" : "Es el primer vídeo",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        savePosition();
        index = next;
        startCurrent();
        setControls(true);
    }

    private void toggleAspect() {
        aspect = (aspect + 1) % 3;
        saveAspect();
        applyAspectNow(); // v31 inmediato, pausado o corriendo
        flash(aspect == 0 ? "Ajustar a pantalla"
                : aspect == 1 ? "Pantalla completa" : "Estirar");
    }

    private void applyAspect() {
        if (videoW <= 0 || videoH <= 0 || root.getWidth() == 0) return;
        float vw = root.getWidth(), vh = root.getHeight();
        float scaleX = 1f, scaleY = 1f;
        if (aspect != 2) {
            float videoRatio = (float) videoW / videoH;
            float viewRatio = vw / vh;
            if (aspect == 0) { // ajustar
                if (videoRatio > viewRatio) scaleY = viewRatio / videoRatio;
                else scaleX = videoRatio / viewRatio;
            } else { // llenar
                if (videoRatio > viewRatio) scaleX = videoRatio / viewRatio;
                else scaleY = viewRatio / videoRatio;
            }
        }
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(scaleX, scaleY, vw / 2f, vh / 2f);
        texture.setTransform(m);
        // v31: aplicar AL INSTANTE esté pausado o corriendo. Sin un
        // fotograma nuevo la TextureView no redibuja la transformación
        // y el cambio solo se veía al dar play; se fuerza redibujo y,
        // en pausa, un seek a la misma posición para generar fotograma.
        texture.requestLayout();
        texture.invalidate();
        if (root != null) root.invalidate();
    }

    private void applyAspectNow() {
        applyAspect();
        if (texture != null) texture.post(this::applyAspect);
        try {
            if (player != null && prepared && !player.isPlaying()) {
                int latest = latestSeekTarget();
                int pos = latest >= 0 ? latest : player.getCurrentPosition();
                int dur = player.getDuration();
                // v42: por la ruta unica (seek plano, uno en vuelo);
                // SEEK_CLOSEST dejaba otro seek pendiente compitiendo
                // con < > y el deslizamiento.
                if (dur > 0) seekExact(clamp(pos, 0, Math.max(0, dur - 1)), false);
            }
        } catch (Exception ignored) {}
    }

    private void toggleRotation() {
        int cur = getRequestedOrientation();
        setRequestedOrientation(cur == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
    }

    private void shareCurrent() {
        if (uris.isEmpty()) return;
        Intent in = new Intent(Intent.ACTION_SEND);
        in.setType("video/*");
        in.putExtra(Intent.EXTRA_STREAM, Uri.parse(uris.get(index)));
        in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(in, "Compartir"));
    }

    private void showMenu(View anchor) {
        // Menú en diálogo (fiable): orden exacto del Leon
        String[] items = {"Proporción de pantalla", "Subtítulo", "Compartir",
                "Ajustes", "Detalles"};
        menuDialog(null, items, -1, which -> {
            switch (which) {
                case 0: aspectDialog(); break;
                case 1: subtitleDialog(); break;
                case 2: shareCurrent(); break;
                case 3: ajustesDialog(); break;
                default: detailsDialog(); break;
            }
        });
    }

    private void saveAspect() {
        // v28: queda guardado para todos los vídeos
        getSharedPreferences("prefs", MODE_PRIVATE).edit()
                .putInt("aspect", aspect).apply();
    }

    private void aspectDialog() {
        // v31: el diálogo se queda abierto, la marca ● se mueve a la
        // opción elegida al tocarla y la proporción se aplica al
        // instante (pausado o corriendo); se cierra tocando fuera.
        String[] labels = {"Ajustar a pantalla", "Pantalla completa", "Estirar"};
        int bg = Videos.nextMenuColor();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(bg);
        TextView head = menuText("Proporción de pantalla", 34, Videos.MENU_TEXT_TURQ);
        head.setBackgroundColor(Videos.shade(bg, 0.78f));
        head.setPadding(dp(22), dp(16), dp(22), dp(16));
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));
        TextView[] rows = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(Videos.shade(bg, 0.78f));
                box.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
            }
            final int which = i;
            TextView row = menuText((i == aspect ? "\u25CF  " : "\u25CB  ") + labels[i],
                    32, Videos.MENU_TEXT_TURQ);
            row.setPadding(dp(22), dp(14), dp(22), dp(14));
            row.setClickable(true);
            pressEffect(row);
            row.setOnClickListener(x -> {
                aspect = which;
                saveAspect();
                applyAspectNow();
                for (int j = 0; j < rows.length; j++)
                    rows[j].setText((j == aspect ? "\u25CF  " : "\u25CB  ") + labels[j]);
                flash(labels[which] + " (guardado)");
                scheduleHide();
            });
            rows[i] = row;
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.addView(box);
        AlertDialog d = new AlertDialog.Builder(this).setView(scroll).create();
        d.show();
        if (d.getWindow() != null)
            d.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
    }

    private static final String[] AFTER_LABELS = {
            "Reproducir el video siguiente", "Repetir el video",
            "Detener la reproducción"};

    /** Diálogo con cabecera azul grisácea como en las fotos (Detalles).
     *  Con green=true (Ajustes, v13): fondo verde completo, letras
     *  azules Olde English, igual que el menú ⋮. */
    private AlertDialog headerDialog(String title, View body) {
        return headerDialog(title, body, false);
    }

    private AlertDialog headerDialog(String title, View body, boolean green) {
        // v27: cada opción que se abre cambia el fondo en ciclo
        // verde -> azul rey -> rosa (Ajustes, Detalles, etc.)
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(bg);
        TextView head = menuText(title, 34, fg);
        head.setBackgroundColor(Videos.shade(bg, 0.78f));
        head.setPadding(dp(20), dp(14), dp(20), dp(14));
        wrap.addView(head, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(body, new LinearLayout.LayoutParams(-1, -2));
        recolorTree(body, bg, fg);
        AlertDialog d = new AlertDialog.Builder(this).setView(wrap).create();
        d.setOnShowListener(x -> {
            if (d.getWindow() != null)
                d.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
        });
        return d;
    }

    private void addRow(LinearLayout box, String title, String summary,
                        View.OnClickListener click) {
        addRow(box, title, summary, click, false);
    }

    private void addRow(LinearLayout box, String title, String summary,
                        View.OnClickListener click, boolean green) {
        if (box.getChildCount() > 0) {
            View div = new View(this);
            div.setBackgroundColor(green ? MENU_GREEN_DARK : 0xFFE0E0E0);
            box.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        if (green) row.setBackgroundColor(MENU_GREEN);
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        row.addView(green ? menuText(title, 29, MENU_BLUE)
                : text(title, 17, 0xFF212121));
        TextView sum = green ? menuText(summary, 24, MENU_BLUE_SOFT)
                : text(summary, 14, 0xFF757575);
        sum.setTag("summary");
        row.addView(sum);
        row.setOnClickListener(click);
        pressEffect(row); // v18
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void setSummary(LinearLayout box, int rowIndex, String value) {
        int seen = -1;
        for (int i = 0; i < box.getChildCount(); i++) {
            View v = box.getChildAt(i);
            if (v instanceof LinearLayout) {
                seen++;
                if (seen == rowIndex) {
                    TextView sum = v.findViewWithTag("summary");
                    if (sum != null) sum.setText(value);
                    return;
                }
            }
        }
    }

    private String onOff(boolean v) { return v ? "Encendido" : "Apagado"; }

    private void ajustesDialog() {
        SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(MENU_GREEN);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MENU_GREEN);
        scroll.addView(box);
        AlertDialog dialog = headerDialog("Ajustes", scroll, true);

        addRow(box, "Después de reproducir el video",
                AFTER_LABELS[clamp(p.getInt("after_play", 0), 0, 2)], v -> {
                    menuDialog("Después de reproducir el video", AFTER_LABELS,
                            p.getInt("after_play", 0), which -> {
                                p.edit().putInt("after_play", which).apply();
                                setSummary(box, 0, AFTER_LABELS[which]);
                            });
                }, true);
        addRow(box, "Reproducir con pantalla bloqueada",
                onOff(p.getBoolean("bg_play", false)), v -> {
                    boolean nv = !p.getBoolean("bg_play", false);
                    p.edit().putBoolean("bg_play", nv).apply();
                    setSummary(box, 1, onOff(nv));
                }, true);
        addRow(box, "Captura de pantalla",
                onOff(p.getBoolean("screenshot_btn", true)), v -> {
                    boolean nv = !p.getBoolean("screenshot_btn", true);
                    p.edit().putBoolean("screenshot_btn", nv).apply();
                    setSummary(box, 2, onOff(nv));
                    applyShotVisibility();
                }, true);
        addRow(box, "Cerrar Videos automáticamente",
                onOff(p.getBoolean("auto_close", false)), v -> {
                    boolean nv = !p.getBoolean("auto_close", false);
                    p.edit().putBoolean("auto_close", nv).apply();
                    setSummary(box, 3, onOff(nv));
                }, true);
        addRow(box, "Brillo", p.getInt("brightness_pct", 66) + "%",
                v -> brightnessDialog(box), true);
        addRow(box, "Velocidad de reproducción", speedLabel(), v -> {
            dialog.dismiss(); speedDialog();
        }, true);
        addRow(box, "Gestos de brillo y volumen",
                onOff(p.getBoolean("gestures", true)), v -> {
                    boolean nv = !p.getBoolean("gestures", true);
                    p.edit().putBoolean("gestures", nv).apply();
                    setSummary(box, 6, onOff(nv));
                }, true);
        addRow(box, "Reanudar donde iba",
                onOff(p.getBoolean("resume", true)), v -> {
                    boolean nv = !p.getBoolean("resume", true);
                    p.edit().putBoolean("resume", nv).apply();
                    setSummary(box, 7, onOff(nv));
                }, true);
        dialog.show();
    }

    private String speedLabel() {
        return speed == 1f ? "x1.0 (normal)" : speedText();
    }

    private void brightnessDialog(LinearLayout ajustesBox) {
        SharedPreferences p = getSharedPreferences("prefs", MODE_PRIVATE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(24), dp(16), dp(24), dp(8));
        wrap.setBackgroundColor(MENU_GREEN);
        TextView pct = menuText(p.getInt("brightness_pct", 66) + "%", 31, MENU_BLUE);
        pct.setGravity(Gravity.CENTER);
        wrap.addView(pct);
        SeekBar bar = new SeekBar(this);
        bar.setMax(99);
        bar.setProgress(clamp(p.getInt("brightness_pct", 66), 1, 100) - 1);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int prog, boolean fromUser) {
                int value = prog + 1;
                pct.setText(value + "%");
                applyBrightness(value / 100f, true);
                if (ajustesBox != null) setSummary(ajustesBox, 4, value + "%");
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        wrap.addView(bar);
        TextView head = menuText("Brillo", 34, MENU_BLUE);
        head.setBackgroundColor(MENU_GREEN_DARK);
        head.setPadding(dp(22), dp(16), dp(22), dp(16));
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(MENU_GREEN);
        outer.addView(head, new LinearLayout.LayoutParams(-1, -2));
        outer.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        Button ok = new Button(this);
        ok.setText("OK");
        ok.setTextSize(28);
        ok.setTextColor(Videos.MENU_TEXT_TURQ);
        ok.setTypeface(gothikFont());
        ok.setShadowLayer(0, 0, 0, 0); // v33 sin contorno
        ok.setBackgroundColor(MENU_GREEN_DARK);
        outer.addView(ok, new LinearLayout.LayoutParams(-1, dp(56)));
        AlertDialog d = new AlertDialog.Builder(this).setView(outer).create();
        ok.setOnClickListener(v -> d.dismiss());
        pressEffect(ok); // v18
        // v27: fondo en ciclo verde/azul rey/rosa al abrirse
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        recolorTree(outer, bg, fg);
        head.setBackgroundColor(Videos.shade(bg, 0.78f));
        ok.setBackgroundColor(Videos.shade(bg, 0.78f));
        d.show();
        if (d.getWindow() != null)
            d.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
    }

    private void speedDialog() {
        String[] labels = {"0.25x", "0.5x", "0.75x", "1.0x (normal)",
                "1.25x", "1.5x", "1.75x", "2.0x", "2.5x", "3.0x"};
        float[] values = SPEED_STEPS;
        int cur = -1;
        for (int i = 0; i < values.length; i++)
            if (values[i] == speed) cur = i;
        menuDialog("Velocidad de reproducción", labels, cur, which -> {
            speed = values[which];
            getSharedPreferences("prefs", MODE_PRIVATE).edit()
                    .putFloat("speed", speed).apply();
            if (speedLabelView != null) speedLabelView.setText(speedText());
            applySpeed();
            flash(labels[which]);
        });
    }

    private void subtitleDialog() {
        if (player == null || !prepared) return;
        MediaPlayer.TrackInfo[] tracks;
        try { tracks = player.getTrackInfo(); } catch (Exception e) { tracks = null; }
        if (tracks == null) tracks = new MediaPlayer.TrackInfo[0];
        List<Integer> textTracks = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add("Sin subtítulos");
        for (int i = 0; i < tracks.length; i++) {
            if (tracks[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT
                    || tracks[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE) {
                textTracks.add(i);
                String lang = tracks[i].getLanguage();
                labels.add("Subtítulos " + (lang == null || lang.isEmpty() ? (i + 1) : lang));
            }
        }
        if (textTracks.isEmpty()) {
            Toast.makeText(this, "Este vídeo no trae subtítulos integrados",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        menuDialog("Subtítulos", labels.toArray(new String[0]), -1, which -> {
            try {
                if (which == 0) {
                    for (int t : textTracks) player.deselectTrack(t);
                } else {
                    player.selectTrack(textTracks.get(which - 1));
                }
            } catch (Exception e) {
                Toast.makeText(this, "No se pudo cambiar el subtítulo",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void detailsDialog() {
        if (uris.isEmpty()) return;
        String fecha = "-", tipo = "-", tamano = "-", ruta = "-";
        int resW = videoW, resH = videoH;
        try (Cursor c = getContentResolver().query(Uri.parse(uris.get(index)),
                new String[]{MediaStore.Video.Media.DATE_MODIFIED,
                        MediaStore.Video.Media.MIME_TYPE,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.RELATIVE_PATH,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.WIDTH,
                        MediaStore.Video.Media.HEIGHT},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                long mod = c.getLong(0);
                if (mod > 0) {
                    fecha = new SimpleDateFormat("dd/MM/yyyy h:mm a",
                            new Locale("es", "MX")).format(new Date(mod * 1000));
                    fecha = fecha.replace("a. m.", "a.m.").replace("p. m.", "p.m.")
                            .replace("a.m", "a.m.").replace("p.m", "p.m.");
                }
                if (c.getString(1) != null) tipo = c.getString(1);
                if (c.getLong(2) > 0) tamano = Videos.fmtSize(c.getLong(2));
                String rel = c.getString(3), name = c.getString(4);
                if (rel != null && !rel.isEmpty())
                    ruta = "/storage/emulated/0/" + rel
                            + (name == null ? titles.get(index) : name);
                else ruta = uris.get(index);
                if (resW <= 0) resW = c.getInt(5);
                if (resH <= 0) resH = c.getInt(6);
            }
        } catch (Exception ignored) {}
        String dur = (player != null && prepared)
                ? Videos.fmtTime(player.getDuration()) : "-";
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(14));
        String[] lines = {
                "Título: " + titles.get(index),
                "Día y hora: " + fecha,
                "Tipo: " + tipo,
                "Duración: " + dur,
                "Resolución: " + resW + "x" + resH,
                "Tamaño: " + tamano,
                "Ruta: " + ruta};
        for (String line : lines) {
            TextView tv = text(line, 20, 0xFF212121); // v28 más grande (recolor: Gothik turquesa)
            tv.setPadding(0, dp(2), 0, dp(2));
            box.addView(tv);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        Button close = new Button(this);
        close.setText("Cerrar");
        outer.addView(close, new LinearLayout.LayoutParams(-1, dp(52)));
        AlertDialog dialog = headerDialog("Detalles", outer);
        close.setOnClickListener(v -> dialog.dismiss());
        pressEffect(close); // v18
        dialog.show();
    }

    private void requestAudioFocus() {
        try {
            if (audio == null) return;
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                    .build();
            audio.requestAudioFocus(focusRequest);
        } catch (Exception ignored) {}
    }

    private void showFatal(Exception e) {
        try {
            showColored(new AlertDialog.Builder(this).setTitle("Video")
                    .setMessage("No se pudo abrir el reproductor.\n\nMotivo: "
                            + e.getClass().getSimpleName() + ": " + e.getMessage())
                    .setPositiveButton("OK", (d, w) -> finish()).create());
        } catch (Exception ignored) { finish(); }
    }

    private void showError(String msg, Exception e) {
        if (isFinishing() || errorShown) return;
        errorShown = true;
        String full = msg + (e != null ? "\n\nMotivo: " + e.getClass().getSimpleName()
                + ": " + e.getMessage() : "");
        try {
            showColored(new AlertDialog.Builder(this).setTitle("Video").setMessage(full)
                    .setNegativeButton("Cerrar", (d, w) -> { errorShown = false; finish(); })
                    .setPositiveButton("Abrir con otro reproductor", (d, w) -> {
                        errorShown = false; openWithOther();
                    }).create());
        } catch (Exception ignored) {
            Toast.makeText(this, full, Toast.LENGTH_LONG).show();
        }
    }

    private void openWithOther() {
        if (uris.isEmpty()) { finish(); return; }
        try {
            Intent in = new Intent(Intent.ACTION_VIEW);
            in.setDataAndType(Uri.parse(uris.get(index)), "video/*");
            in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            // Excluir esta app del selector
            Intent chooser = Intent.createChooser(in, "Abrir con");
            chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                    new android.content.ComponentName[]{getComponentName()});
            startActivity(chooser);
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "No hay otro reproductor disponible",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Captura de pantalla del vídeo (botón Leon): guarda el fotograma en Pictures. */
    private void captureFrame() {
        try {
            if (texture == null || !texture.isAvailable()) {
                Toast.makeText(this, "Espera a que el vídeo se vea para capturar",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            Bitmap bmp = texture.getBitmap();
            if (bmp == null) {
                Toast.makeText(this, "No se pudo capturar este fotograma",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String name = "Captura_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                    .format(new Date()) + ".jpg";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Video");
            cv.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri out = getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (out == null) throw new IllegalStateException("MediaStore no creó la imagen");
            try (OutputStream os = getContentResolver().openOutputStream(out)) {
                if (os == null || !bmp.compress(Bitmap.CompressFormat.JPEG, 92, os))
                    throw new IllegalStateException("No se pudo guardar la captura");
            }
            cv.clear();
            cv.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(out, cv, null, null);
            flash("Captura guardada");
            Toast.makeText(this, "Captura guardada en Pictures/Video: " + name,
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar la captura: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        savePosition();
        boolean bg = getSharedPreferences("prefs", MODE_PRIVATE)
                .getBoolean("bg_play", false);
        if (bg && player != null && prepared && player.isPlaying()) {
            acquireWakeLock(); // audio sigue con pantalla bloqueada
        } else if (player != null && prepared && player.isPlaying()) {
            player.pause();
            playBtn.setIcon("play");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        releaseWakeLock();
        applyImmersive();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }
    /** v24: la barra de ESTADO siempre escondida en el reproductor.
     *  La de NAVEGACIÓN sigue a la interfaz: tocar la pantalla muestra
     *  la interfaz y SOLO la barra de navegación (para entrar/salir
     *  fácil sin deslizar desde el borde, en vertical y horizontal);
     *  tocar otra vez (o el auto-ocultado) esconde interfaz y
     *  navegación. Mientras la interfaz está visible la navegación
     *  NO se auto-esconde sola: solo se va con la interfaz. */
    private void applyImmersive() {
        syncNavBarWithControls();
    }
    private void syncNavBarWithControls() {
        try {
                getWindow().setDecorFitsSystemWindows(false);
                android.view.WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    c.hide(android.view.WindowInsets.Type.statusBars());
                    if (controlsVisible) {
                        c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_DEFAULT);
                        c.show(android.view.WindowInsets.Type.navigationBars());
                    } else {
                        c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                        c.hide(android.view.WindowInsets.Type.navigationBars());
                    }
                }
            }
        catch (Throwable ignored) {}
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VideoLG:bg");
                wakeLock.setReferenceCounted(false);
            }
            if (!wakeLock.isHeld()) wakeLock.acquire(4 * 60 * 60 * 1000L);
        } catch (Exception ignored) {}
    }
    private void releaseWakeLock() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); }
        catch (Exception ignored) {}
    }

    @Override protected void onDestroy() {
        releaseWakeLock();
        ui.removeCallbacks(ticker);
        try { if (audio != null && focusRequest != null) audio.abandonAudioFocusRequest(focusRequest); } catch (Exception ignored) {}
        releasePlayer();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        savePosition();
        finishCube();
    }
}
