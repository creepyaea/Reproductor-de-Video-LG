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
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.media.AudioTrack;
import android.media.PlaybackParams;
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
    private View dimOverlay; // v58 oscurece el vídeo al instante
    private MediaPlayer player;
    private Surface surface;
    private SurfaceTexture surfaceTexture; // v57 calidad original
    private int bufferW, bufferH; // v57 tamaño de búfer ya fijado
    private List<String> uris = new ArrayList<>();
    private List<String> titles = new ArrayList<>();
    private int index = 0;
    private boolean prepared = false, controlsVisible = true, muted = false;
    private int volBeforeMute = 0;
    private int aspect = 0; // 0 ajustar, 1 llenar, 2 estirar
    private float speed = 1f;
    private static final float[] SPEED_STEPS = {0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f,2.5f,3f};
    private int videoW, videoH;
    // v54: diagnóstico/selección de audio (grabaciones de iPhone sin
    // sonido: pista muda, varias pistas o códec no compatible).
    private static class TrackProbe {
        int index, channels, sampleRate, width, height, bitrate;
        String mime = "", lang = "";
        boolean audio, video, text;
    }
    // v55: subtitulos ES/EN automaticos (pista integrada o .srt/.vtt
    // externo con el mismo nombre). Sin reconocimiento de voz: no se
    // inventan subtitulos si el video no trae pista/archivo.
    private static class Cue { int start, end; String text; }
    private OutlineTextView subtitleView;
    private int subtitleMode = 0; // 0 automatico, 1 espanol, 2 ingles, 3 apagado
    private final java.util.Map<String, List<Cue>> externalSubs =
            new java.util.HashMap<>();
    private String externalSubsUri = "";
    private boolean externalSubsLoading = false;
    private List<Cue> activeExternalCues;
    private final Runnable subtitleTicker = new Runnable() {
        public void run() {
            updateExternalSubtitle();
            if (activeExternalCues != null) ui.postDelayed(this, 200);
        }
    };
    private List<TrackProbe> probeTracks = new ArrayList<>();
    private String probeUri = "";
    private boolean audioSelectionApplied = false;
    private boolean audioNoticeShown = false;
    private int fallbackExtractorTrack = -1;
    private AudioFallback audioFallback;

    private FrameLayout root;
    private LinearLayout topBar, bottomBar;
    private boolean bottomPortrait = true; // v22: panel según orientación
    private int insetL, insetT, insetR, insetB; // v25 insets barras/corte
    private android.animation.ValueAnimator controlsFade; // v48 funde solo barras sin saliente (no el panel inferior)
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
    // v59: mínimo de brillo visible (antes 1% + capa 94% = ultra
    // bajo, casi negro). El mínimo queda en 18%.
    private static final float MIN_BRIGHTNESS = 0.18f;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private android.graphics.Typeface oldeFont() {
        try { return android.graphics.Typeface.createFromAsset(getAssets(), "fonts/OldeEnglish.ttf"); }
        catch (Exception e) { return android.graphics.Typeface.DEFAULT_BOLD; }
    }
    // v49: opciones de menú/diálogo en Vampire Wars (la última
    // fuente que mandó Tadeo; no Olde English), rojo oscuro sin
    // contorno como v33. Títulos se quedan en Olde English.
    private android.graphics.Typeface vampireFont;
    private android.graphics.Typeface gothikFont() {
        if (vampireFont == null) {
            try { vampireFont = android.graphics.Typeface.createFromAsset(
                    getAssets(), "fonts/Vampire_Wars.ttf"); }
            catch (Exception e) { vampireFont = oldeFont(); }
        }
        return vampireFont;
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
        subtitleMode = 3; // v56: sin opción de subtítulos (pedido de Tadeo)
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

    /** v49: opciones de menú en Vampire Wars, rojo oscuro sin
     *  contorno, sobre fondo verde/azul rey/rosa. */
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
        menuDialog(title, items, checked, onPick, false);
    }
    private void menuDialog(String title, String[] items, int checked,
                            java.util.function.IntConsumer onPick,
                            boolean oldeRows) {
        // v27: cada opción que se abre cambia el fondo en ciclo
        // verde -> azul rey -> rosa
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(bg);
        if (title != null) {
            TextView head = menuText(title, 34, fg);
            head.setTypeface(oldeFont()); // v49: título como ya se veía
            head.setTag("menuTitle");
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
            if (oldeRows) row.setTypeface(oldeFont()); // v55 menu ⋮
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
            tv.setTextColor(Videos.MENU_TEXT_TURQ); // v33 rojo oscuro
            // v49: títulos como ya se veían (Olde English); opciones
            // y demás textos en Vampire Wars.
            boolean isTitle = tv.getId() == android.R.id.title
                    || "menuTitle".equals(tv.getTag());
            tv.setTypeface(isTitle ? oldeFont() : gothikFont());
            if (tv instanceof OutlineTextView) {
                ((OutlineTextView) tv).outlineRatio = 0f; // v33 sin contorno
            } else {
                tv.setShadowLayer(0, 0, 0, 0); // v33 sin contorno/sombra
                // v49: agrandar una sola vez aunque se recoloree de
                // nuevo tras el layout.
                if (tv.getTag() == null) {
                    tv.setTag("recolored");
                    float px = tv.getTextSize();
                    if (px > 0)
                        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px * 1.18f);
                }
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
            View decor = d.getWindow().getDecorView();
            recolorTree(decor, bg, fg);
            // v49: recolorear tras el layout por si alguna fila/vista
            // del diálogo se crea después de show().
            decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                        int ol, int ot, int orr, int ob) {
                    v.removeOnLayoutChangeListener(this);
                    recolorTree(decor, bg, fg);
                }
            });
            decor.postDelayed(() -> recolorTree(decor, bg, fg), 80);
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
                int h = Math.round(root.getHeight() * (portrait ? 0.24f : 0.45f)); // v59 vertical más corta
                int w = dp(portrait ? 48 : 52); // v59 vertical más ancha (36->48)
                // v57: solo relayout si cambió el tamaño. Antes se
                // llamaba setLayoutParams en CADA movimiento del dedo
                // y ese relayout de toda la pantalla era el retraso
                // que se sentía al deslizar el brillo.
                if (lp.height != h || lp.width != w) {
                    lp.height = h; lp.width = w;
                    setLayoutParams(lp);
                }
            }
            if (getVisibility() != View.VISIBLE) setVisibility(View.VISIBLE);
            invalidate();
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
            float sx, sy, startBright, startScreenX; long downAt;
            int startVol;
            boolean decided, vertical, gesturesOn, levelIsBrightness;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getX(); sy = e.getY();
                        downAt = System.currentTimeMillis();
                        decided = false; vertical = false;
                        levelIsBrightness = false;
                        // v57: cachear en DOWN; leer prefs y la
                        // posición en pantalla en cada MOVE metía
                        // trabajo en la ruta caliente del gesto.
                        gesturesOn = getSharedPreferences("prefs", MODE_PRIVATE)
                                .getBoolean("gestures", true);
                        int[] loc = new int[2];
                        v.getLocationOnScreen(loc);
                        startScreenX = loc[0] + sx;
                        startBright = brightness < 0 ? 0.66f : brightness;
                        startVol = audio != null
                                ? audio.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!levelGesture) return true;
                        float dx = e.getX() - sx, dy = e.getY() - sy;
                        // v58: umbral 4dp, responde al empezar a deslizar.
                        if (!decided && (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4))) {
                            decided = true;
                            vertical = Math.abs(dy) >= Math.abs(dx);
                        }
                        if (decided && vertical && gesturesOn) {
                            levelIsBrightness = applyLevelGesture(
                                    startScreenX, dy, startBright, startVol);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!decided
                                && Math.abs(e.getX() - sx) < dp(14)
                                && Math.abs(e.getY() - sy) < dp(14)
                                && System.currentTimeMillis() - downAt < 350) {
                            setControls(!controlsVisible);
                        }
                        // v57: guardar el brillo una sola vez, al soltar
                        if (levelIsBrightness) applyBrightness(brightness, true);
                        levelIsBrightness = false;
                        scheduleHide();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (levelIsBrightness) applyBrightness(brightness, true);
                        levelIsBrightness = false;
                        return true;
                }
                return true;
            }
        });
    }

    /** v26: brillo (mitad izquierda) / volumen (mitad derecha) por
     *  deslizamiento vertical, compartido por el vídeo y la zona roja. */
    /** Devuelve true si el gesto fue de brillo (lado izquierdo). */
    private boolean applyLevelGesture(float startScreenX, float dy,
                                   float startBright, int startVol) {
        if (root == null || levelBar == null || audio == null) return false;
        float frac = -dy / Math.max(1, root.getHeight());
        FrameLayout.LayoutParams lp2 =
                (FrameLayout.LayoutParams) levelBar.getLayoutParams();
        if (startScreenX < root.getWidth() / 2f) {
            // v58: como el LG original del video de Tadeo: un
            // deslizamiento CORTO recorre todo el brillo. El rango
            // completo (0 a 100%) se hace en solo 130dp de dedo,
            // igual en vertical u horizontal. La v57 (x2.2 sobre
            // toda la altura) todavía se sentía muy lenta.
            // Sin guardar prefs en cada MOVE (se guarda al soltar).
            // Ojo: no asignar brightness antes, applyBrightness
            // compara contra el valor anterior.
            float brightDelta = -dy / Math.max(1f, dp(130));
            applyBrightness(clampF(startBright + brightDelta, MIN_BRIGHTNESS, 1f), false);
            int grav = Gravity.START | Gravity.CENTER_VERTICAL;
            int lm = insetL + dp(14);
            if (lp2.gravity != grav || lp2.leftMargin != lm
                    || lp2.rightMargin != 0) {
                lp2.gravity = grav; lp2.leftMargin = lm; lp2.rightMargin = 0;
                levelBar.setLayoutParams(lp2);
            }
            levelBar.show("sun", brightness);
            return true;
        } else {
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int vol = clamp(Math.round(startVol + frac * max), 0, max);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0);
            muted = vol == 0;
            if (speakerBtn != null) speakerBtn.setIcon(muted ? "mute" : "speaker");
            int grav = Gravity.END | Gravity.CENTER_VERTICAL;
            int rm = insetR + dp(14);
            if (lp2.gravity != grav || lp2.rightMargin != rm
                    || lp2.leftMargin != 0) {
                lp2.gravity = grav; lp2.rightMargin = rm; lp2.leftMargin = 0;
                levelBar.setLayoutParams(lp2);
            }
            levelBar.show("speaker", max == 0 ? 0 : vol / (float) max);
            return false;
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
        texture.setOpaque(true); // v57: sin mezcla alfa, imagen directa
        texture.setSurfaceTextureListener(this);
        root.addView(texture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        // v58: capa negra translúcida sobre el vídeo. El brillo se
        // aplica cambiando su alfa, que la GPU pinta AL INSTANTE,
        // sin esperar la rampa/animación de brillo del sistema
        // (eso era el retraso: el sistema subía/bajaba el brillo
        // poco a poco aunque el dedo ya hubiera llegado).
        // No consume toques: los gestos llegan al vídeo de abajo.
        // Los controles quedan encima y se siguen viendo.
        dimOverlay = new View(this);
        dimOverlay.setBackgroundColor(Color.BLACK);
        dimOverlay.setClickable(false);
        dimOverlay.setFocusable(false);
        root.addView(dimOverlay, new FrameLayout.LayoutParams(-1, -1));
        updateDimOverlay();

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

        // v55: subtitulos estilo pelicula: Olde English mediano,
        // amarillo con contorno negro, abajo al centro.
        subtitleView = new OutlineTextView();
        subtitleView.setText(""); subtitleView.setTextSize(24);
        subtitleView.setTextColor(0xFFFFFF00); // amarillo
        subtitleView.outline = true;
        subtitleView.outlineColor = Color.BLACK;
        subtitleView.outlineRatio = 0.16f;
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setTypeface(oldeFont());
        subtitleView.setPadding(dp(14), dp(4), dp(14), dp(4));
        subtitleView.setVisibility(View.GONE);
        subtitleView.setClickable(false); subtitleView.setFocusable(false);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(-1, -2);
        subLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        subLp.leftMargin = dp(24); subLp.rightMargin = dp(24);
        subLp.bottomMargin = dp(150);
        root.addView(subtitleView, subLp);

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
        bottomBar.setBackgroundColor(0x45A70000); // v59: rojo otro 10% más transparente (alfa 30%->27%)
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
            // v47: reservar el inset MAYOR visto en esta orientación.
            // Al mostrar/esconder la navegación con la interfaz el
            // inset cambia y el panel (barra amarilla) se reacomodaba
            // a mitad del fundido: ese era el trabón/salto. Con el
            // máximo reservado el acomodo nunca cambia durante el fade.
            int nl = Math.max(insetL, _bars.left), nt = Math.max(insetT, _bars.top);
            int nr = Math.max(insetR, _bars.right), nb = Math.max(insetB, _bars.bottom);
            if (nl != insetL || nt != insetT || nr != insetR || nb != insetB) {
                insetL = nl; insetT = nt; insetR = nr; insetB = nb;
                applyBarInsets();
                root.post(this::positionShot);
            }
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
            lp3.height = Math.round(root.getHeight() * (root.getHeight() > root.getWidth() ? 0.24f : 0.45f)); // v59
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
            float startX, startY, lastX, startBright, startScreenX;
            long downTime;
            int startVol, startPos, scrubTarget;
            boolean horizontal = false, decided = false;
            boolean scrubbing = false, wasPlayingScrub = false;
            boolean aboveSeek = false;
            boolean gesturesOn = true, levelIsBrightness = false; // v57
            android.view.VelocityTracker velocity = null;
            public boolean onTouch(View v, MotionEvent e) {
                // v57: nada de leer prefs en cada evento; se cachea en DOWN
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
                        levelIsBrightness = false;
                        gesturesOn = getSharedPreferences("prefs", MODE_PRIVATE)
                                .getBoolean("gestures", true);
                        int[] xy = new int[2];
                        v.getLocationOnScreen(xy);
                        startScreenX = xy[0] + startX;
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
                        // v58: el gesto VERTICAL (brillo/volumen) se
                        // decide a los 4dp para que el brillo cambie
                        // al instante. El horizontal conserva su
                        // umbral de 12dp para no robar el scrub.
                        if (!decided) {
                            if (Math.abs(dy) > dp(4)
                                    && Math.abs(dy) >= Math.abs(dx)) {
                                decided = true; horizontal = false;
                            } else if (Math.abs(dx) > dp(12)
                                    && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                                decided = true; horizontal = true;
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
                        } else if (aboveSeek && gesturesOn) {
                            levelIsBrightness = applyLevelGesture(
                                    startScreenX, dy, startBright, startVol);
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
                        // v57: guardar el brillo una sola vez, al soltar
                        if (levelIsBrightness) applyBrightness(brightness, true);
                        levelIsBrightness = false;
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
        insetL = insetT = insetR = insetB = 0; // v47 nueva orientación, nuevos insets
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
                lp.height = Math.round(root.getHeight() * (portrait ? 0.24f : 0.45f)); // v59 vertical más corta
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
        // v40: la linea quedaba en la orilla superior del panel.
        // v59: bajarla un poco más (6dp) a petición; el margen
        // inferior negativo compensa para que el panel y los
        // controles no se muevan, solo baja la barra.
        seekLp.topMargin = -dp(portrait ? 8 : 10);
        seekLp.bottomMargin = -dp(6);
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
        TextView minus = text("−", 22, Color.WHITE); // v57 un poco más chico
        minus.setGravity(Gravity.CENTER);
        GradientDrawable minusBg = new GradientDrawable();
        minusBg.setShape(GradientDrawable.OVAL);
        minusBg.setColor(0x66000000);
        minusBg.setStroke(dp(2), 0xFF39FF14); // verde neón brilloso
        minus.setBackground(minusBg);
        minus.setContentDescription("Bajar velocidad");
        minus.setOnClickListener(v -> changeSpeed(-1));
        pressEffect(minus);
        speedRow.addView(minus, new LinearLayout.LayoutParams(dp(38), dp(38))); // v57: 44->38, estorbaba
        speedLabelView = text(speedText(), 16, Color.WHITE); // v57
        speedLabelView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        speedLabelView.setGravity(Gravity.CENTER);
        speedLabelView.setShadowLayer(3f, 0, 0, Color.BLACK);
        speedLabelView.setOnClickListener(v -> speedDialog());
        pressEffect(speedLabelView);
        speedRow.addView(speedLabelView, new LinearLayout.LayoutParams(dp(52), dp(38))); // v57: 60x44->52x38
        TextView plus = text("+", 22, Color.WHITE); // v57 un poco más chico
        plus.setGravity(Gravity.CENTER);
        GradientDrawable plusBg = new GradientDrawable();
        plusBg.setShape(GradientDrawable.OVAL);
        plusBg.setColor(0x66000000);
        plusBg.setStroke(dp(2), 0xFFFF7A00); // v30 naranja neón brilloso (antes amarillo)
        plus.setBackground(plusBg);
        plus.setContentDescription("Subir velocidad");
        plus.setOnClickListener(v -> changeSpeed(1));
        pressEffect(plus);
        speedRow.addView(plus, new LinearLayout.LayoutParams(dp(38), dp(38))); // v57: 44->38, estorbaba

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
                    new FrameLayout.LayoutParams(dp(128), dp(38)); // v57: 152x44->128x38
            speedLp.gravity = Gravity.END | Gravity.BOTTOM;
            speedLp.rightMargin = isPortrait() ? insetR + dp(2) : 0; // v32 esquina en horizontal
            speedLp.bottomMargin = dp(150); // se ajusta en positionShot()
            if (root != null) root.addView(speedRow, speedLp);
            speedRow.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
            speedRow.setAlpha(controlsVisible ? 1f : 0f); // v48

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
                    new FrameLayout.LayoutParams(dp(128), dp(38)); // v57: 152x44->128x38
            speedLp.gravity = Gravity.END | Gravity.BOTTOM;
            speedLp.rightMargin = isPortrait() ? insetR + dp(2) : 0; // v32 esquina en horizontal
            speedLp.bottomMargin = dp(120); // se ajusta en positionShot()
            if (root != null) root.addView(speedRow, speedLp);
            speedRow.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
            speedRow.setAlpha(controlsVisible ? 1f : 0f); // v48

            bottomBar.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }

        // v48: el panel inferior NUNCA se funde ni lleva capa de
        // hardware: la linea/bola sobresalen por encima de sus
        // limites (margen superior negativo del SeekBar) y la capa
        // las recortaba a la mitad (video de Tadeo: bola cortada,
        // panel incompleto/trabado). Aparece/desaparece completo
        // al instante, alpha siempre 1, sin translation.
        bottomBar.animate().cancel();
        bottomBar.setLayerType(View.LAYER_TYPE_NONE, null);
        bottomBar.setTranslationX(0f);
        bottomBar.setTranslationY(0f);
        bottomBar.setAlpha(1f);
        bottomBar.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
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
    private void positionSubtitle() {
        if (subtitleView == null) return;
        FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
        int h = bottomBar != null ? bottomBar.getHeight() : 0;
        if (h <= 0) h = dp(140);
        lp.bottomMargin = controlsVisible ? h + dp(10) : insetB + dp(24);
        subtitleView.setLayoutParams(lp);
        subtitleView.bringToFront();
    }
    private void positionShot() {
        positionSubtitle();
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
        if (uris.isEmpty() || index < 0 || index >= uris.size()) return false;
        // v50: favorito compartido con la Galería (antes quedaba en un
        // booleano local por hash y no aparecía en ningún lugar)
        return Videos.isFavorite(this, uris.get(index));
    }
    private void toggleFavorite() {
        if (uris.isEmpty() || index < 0 || index >= uris.size()) return;
        boolean fav = !isFavorite();
        Videos.setFavorite(this, uris.get(index), fav);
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
        // v48 (repetición del trabón): el panel inferior con la barra
        // amarilla NO entra al fundido. En v47 llevaba alpha +
        // LAYER_TYPE_HARDWARE y la capa recortaba todo lo que
        // sobresale de sus límites: la línea y la bola verde van con
        // margen superior negativo sobre la orilla del panel, así que
        // se veían cortadas a la mitad e incompletas durante (y tras)
        // la transición. Ahora el panel aparece/desaparece COMPLETO
        // al instante (alpha 1 siempre, sin capa, sin translation) y
        // solo funden las barras sin saliente: superior, captura y
        // velocidad. Sin capas de hardware en ninguna (nada que
        // recortar) y el estado final se fuerza al terminar.
        if (bottomBar != null) {
            bottomBar.animate().cancel();
            bottomBar.setLayerType(View.LAYER_TYPE_NONE, null);
            bottomBar.setTranslationX(0f);
            bottomBar.setTranslationY(0f);
            bottomBar.setAlpha(1f);
            bottomBar.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) bottomBar.bringToFront();
        }
        final java.util.List<View> bars = new java.util.ArrayList<>();
        if (topBar != null) bars.add(topBar);
        if (shotBtn != null) bars.add(shotBtn);
        if (speedOverlay && speedRowView != null) bars.add(speedRowView);
        if (controlsFade != null) controlsFade.cancel();
        // Alpha actual de una barra que sí funde (la superior), para
        // que tocar a mitad del fundido no reinicie desde 0/1.
        float from = topBar != null ? topBar.getAlpha() : (show ? 0f : 1f);
        if (show) {
            for (View bar : bars) {
                bar.animate().cancel();
                bar.setLayerType(View.LAYER_TYPE_NONE, null);
                bar.setTranslationX(0f);
                bar.setTranslationY(0f);
                if (bar == shotBtn) applyShotVisibility();
                else bar.setVisibility(View.VISIBLE);
                bar.setAlpha(from);
            }
            if (speedOverlay && speedRowView != null) positionShot();
            if (shotBtn != null) shotBtn.bringToFront();
            if (speedOverlay && speedRowView != null) speedRowView.bringToFront();
        }
        final float target = show ? 1f : 0f;
        int dur = Math.max(1, Math.round(fadeMs * Math.abs(target - from)));
        final android.animation.ValueAnimator fade =
                android.animation.ValueAnimator.ofFloat(from, target);
        controlsFade = fade;
        fade.setDuration(dur);
        fade.setInterpolator(new android.view.animation.DecelerateInterpolator());
        fade.addUpdateListener(a -> {
            float alpha = (Float) a.getAnimatedValue();
            for (View bar : bars) if (bar.getVisibility() == View.VISIBLE) bar.setAlpha(alpha);
        });
        fade.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                // Solo el animador vigente manda el estado final; uno
                // cancelado por un toque nuevo no toca nada.
                if (cancelled || controlsFade != fade) return;
                for (View bar : bars) {
                    bar.setLayerType(View.LAYER_TYPE_NONE, null);
                    bar.setTranslationX(0f);
                    bar.setTranslationY(0f);
                    bar.setAlpha(target);
                    if (!controlsVisible) bar.setVisibility(View.GONE);
                }
                if (bottomBar != null) {
                    bottomBar.setAlpha(1f);
                    bottomBar.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
                }
            }
        });
        fade.start();
        positionSubtitle();
        if (show) scheduleHide();
        else ui.removeCallbacks(hideControls);
    }

    private void scheduleHide() {
        ui.removeCallbacks(hideControls);
        if (controlsVisible) ui.postDelayed(hideControls, 3500);
    }

    /** v58: alfa de la capa que oscurece el vídeo según el brillo. */
    private void updateDimOverlay() {
        if (dimOverlay == null) return;
        float b = brightness < 0 ? 0.66f : brightness;
        dimOverlay.setAlpha(clampF((1f - b) * 0.90f, 0f, 0.90f)); // v59 mínimo visible
    }

    private void applyBrightness(float value, boolean persist) {
        float nv = clampF(value, MIN_BRIGHTNESS, 1f); // v59 piso 18%
        brightness = nv;
        // v58: el cambio se ve AL INSTANTE en la capa sobre el
        // vídeo, en el mismo fotograma que se mueve el dedo.
        updateDimOverlay();
        // La ventana se deja al máximo UNA sola vez; el nivel real
        // lo da la capa. Así el sistema no anima/rampa el brillo
        // (esa rampa era el retraso) y no hay setAttributes en
        // cada movimiento del dedo.
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (lp.screenBrightness != 1f) {
            lp.screenBrightness = 1f;
            getWindow().setAttributes(lp);
        }
        if (persist) getSharedPreferences("prefs", MODE_PRIVATE).edit()
                .putInt("brightness_pct", Math.round(brightness * 100)).apply();
    }

    private void applyShotVisibility() {
        if (shotBtn == null) return;
        boolean on = getSharedPreferences("prefs", MODE_PRIVATE)
                .getBoolean("screenshot_btn", true);
        shotBtn.setVisibility(on && controlsVisible ? View.VISIBLE : View.GONE);
        // v48: si estaba apagado durante el fundido su alpha quedó
        // atrás; al encenderlo sigue el alpha de la barra superior.
        shotBtn.setAlpha(controlsVisible
                ? (topBar != null ? topBar.getAlpha() : 1f) : 0f);
    }

    // ---- MediaPlayer ----
    /** v57 CALIDAD ORIGINAL: fijar el búfer de la superficie al
     *  tamaño REAL del vídeo. Sin esto, el decodificador renderiza
     *  al tamaño de la vista/pantalla (o menor) y luego la GPU lo
     *  estira: por eso algunos vídeos se veían borrosos. Con el
     *  búfer nativo, el vídeo se decodifica en su resolución
     *  original y la pantalla solo lo reduce, que se ve nítido. */
    private void applyNativeBufferSize() {
        if (surfaceTexture == null || videoW <= 0 || videoH <= 0) return;
        if (bufferW == videoW && bufferH == videoH) return;
        try {
            surfaceTexture.setDefaultBufferSize(videoW, videoH);
            bufferW = videoW; bufferH = videoH;
        } catch (Exception ignored) {}
    }

    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        surfaceTexture = st;
        bufferW = 0; bufferH = 0; // superficie nueva: refijar búfer
        applyNativeBufferSize();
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
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        surfaceTexture = st;
        // Al girar/cambiar la vista, TextureView puede regresar el
        // búfer al tamaño de la vista; se refija al nativo (v57),
        // también tras el layout por si lo pisa después.
        bufferW = 0; bufferH = 0;
        applyNativeBufferSize();
        if (texture != null) texture.post(() -> {
            bufferW = 0; bufferH = 0;
            applyNativeBufferSize();
        });
        applyAspect();
    }
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        if (surfaceTexture == st) { surfaceTexture = null; bufferW = 0; bufferH = 0; }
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
        audioSelectionApplied = false;
        audioNoticeShown = false;
        fallbackExtractorTrack = -1;
        probeTracks = new ArrayList<>();
        probeUri = uris.get(index);
        clearSubtitles();
        // v56: no se cargan subtítulos externos ni integrados
        probeCurrentAsync(probeUri);
        player = new MediaPlayer();
        try {
            player.setSurface(surface);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            requestAudioFocus();
            player.setDataSource(this, Uri.parse(uris.get(index)));
            player.setOnTimedTextListener((mp, text) -> {
                if (mp != player || subtitleMode == 3
                        || activeExternalCues != null) return;
                String t = text == null ? null : text.getText();
                showSubtitleText(t);
            });
            player.setOnPreparedListener(mp -> {
              try {
                prepared = true;
                if (seek != null && mp.getDuration() > 0) seek.setMax(mp.getDuration());
                videoW = mp.getVideoWidth();
                videoH = mp.getVideoHeight();
                bufferW = 0; bufferH = 0;
                applyNativeBufferSize(); // v57 calidad original
                applyAspect();
                applyAudioSelection(); // v54 pista de audio preferida
                applySubtitleSelection(); // v55 ES/EN automatico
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
            // v57: si el tamaño del vídeo cambia a mitad (o llega
            // tarde), refijar el búfer a la resolución original.
            player.setOnVideoSizeChangedListener((mp, w, h) -> {
                if (mp != player || w <= 0 || h <= 0) return;
                if (w != videoW || h != videoH) {
                    videoW = w; videoH = h;
                    bufferW = 0; bufferH = 0;
                    applyNativeBufferSize();
                    applyAspect();
                }
            });
            try {
                player.setVideoScalingMode(
                        MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT);
            } catch (Exception ignored) {}
            player.prepareAsync();
        } catch (Exception e) {
            showError("No se pudo abrir el vídeo.", e);
        }
    }

    private void releasePlayer() {
        stopAudioFallback(); // v54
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
        if (nv == speed) return; // v50: sin recuadro central de velocidad
        speed = nv;
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putFloat("speed", speed).apply();
        if (speedLabelView != null) speedLabelView.setText(speedText());
        applySpeed();
        // v50: la velocidad solo se ve en su etiqueta − x1.0 +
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
        // v56: sin Subtítulo; Audio se queda. Todas las filas de
        // este recuadro en Olde English (oldeRows=true).
        String[] items = {"Proporción de pantalla", "Audio",
                "Compartir", "Ajustes", "Detalles"};
        menuDialog(null, items, -1, which -> {
            switch (which) {
                case 0: aspectDialog(); break;
                case 1: audioDialog(); break;
                case 2: shareCurrent(); break;
                case 3: ajustesDialog(); break;
                default: detailsDialog(); break;
            }
        }, true); // v55/v56: este recuadro en Olde English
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
        head.setTypeface(oldeFont()); // v49: título como ya se veía
        head.setTag("menuTitle");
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
        head.setTypeface(oldeFont()); // v49: título como ya se veía
        head.setTag("menuTitle");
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
        TextView pct = menuText(clamp(p.getInt("brightness_pct", 66), 18, 100) + "%", 31, MENU_BLUE); // v59 mínimo 18%
        pct.setGravity(Gravity.CENTER);
        wrap.addView(pct);
        SeekBar bar = new SeekBar(this);
        bar.setMax(82); // v59: 18% a 100%
        bar.setProgress(clamp(p.getInt("brightness_pct", 66), 18, 100) - 18);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int prog, boolean fromUser) {
                int value = prog + 18; // v59 mínimo 18%
                pct.setText(value + "%");
                applyBrightness(value / 100f, true);
                if (ajustesBox != null) setSummary(ajustesBox, 4, value + "%");
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        wrap.addView(bar);
        TextView head = menuText("Brillo", 34, MENU_BLUE);
        head.setTypeface(oldeFont()); // v49: título como ya se veía
        head.setTag("menuTitle");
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

    // ---- v55: subtitulos ES/EN automaticos ----
    private static String normalizeLang(String lang) {
        if (lang == null) return "";
        String l = lang.trim().toLowerCase(Locale.ROOT);
        if (l.startsWith("es") || l.startsWith("spa") || l.contains("spanish")
                || l.contains("espanol") || l.contains("español")
                || l.contains("castellano")) return "es";
        if (l.startsWith("en") || l.startsWith("eng") || l.contains("english")
                || l.contains("ingles") || l.contains("inglés")) return "en";
        return "";
    }
    private String audioLanguage() {
        for (TrackProbe t : probeTracks)
            if (t.audio && !normalizeLang(t.lang).isEmpty())
                return normalizeLang(t.lang);
        try {
            if (player != null) {
                MediaPlayer.TrackInfo[] tr = player.getTrackInfo();
                if (tr != null) for (MediaPlayer.TrackInfo t : tr)
                    if (t.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO
                            && !normalizeLang(t.getLanguage()).isEmpty())
                        return normalizeLang(t.getLanguage());
            }
        } catch (Exception ignored) {}
        return "";
    }
    /** Automatico: detecta el idioma del audio y pone subtitulos en
     *  el otro (audio ingles -> espanol, audio espanol -> ingles);
     *  si no se sabe, espanol primero. */
    private String desiredSubtitleLang() {
        if (subtitleMode == 1) return "es";
        if (subtitleMode == 2) return "en";
        String a = audioLanguage();
        return "es".equals(a) ? "en" : "es";
    }
    private void clearSubtitles() {
        activeExternalCues = null;
        ui.removeCallbacks(subtitleTicker);
        externalSubs.clear();
        externalSubsUri = "";
        showSubtitleText(null);
    }
    private void showSubtitleText(String t) {
        if (subtitleView == null) return;
        String clean = t == null ? "" : t.replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ").trim();
        if (clean.isEmpty()) {
            subtitleView.setText("");
            subtitleView.setVisibility(View.GONE);
        } else {
            subtitleView.setText(clean);
            subtitleView.setVisibility(View.VISIBLE);
            subtitleView.bringToFront();
        }
    }
    private List<Integer> embeddedTextTracks() {
        List<Integer> out = new ArrayList<>();
        try {
            if (player == null) return out;
            MediaPlayer.TrackInfo[] tr = player.getTrackInfo();
            if (tr == null) return out;
            for (int i = 0; i < tr.length; i++)
                if (tr[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT
                        || tr[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE)
                    out.add(i);
        } catch (Exception ignored) {}
        return out;
    }
    private String embeddedTrackLang(int trackIndex) {
        for (TrackProbe t : probeTracks)
            if (t.index == trackIndex && t.text)
                return normalizeLang(t.lang);
        try {
            MediaPlayer.TrackInfo[] tr = player.getTrackInfo();
            if (tr != null && trackIndex < tr.length)
                return normalizeLang(tr[trackIndex].getLanguage());
        } catch (Exception ignored) {}
        return "";
    }
    /** Aplica el modo guardado. Devuelve true si quedo una pista o
     *  archivo externo activo. */
    private boolean applySubtitleSelection() {
        if (subtitleMode == 3) {
            activeExternalCues = null;
            ui.removeCallbacks(subtitleTicker);
            for (int t : embeddedTextTracks())
                try { player.deselectTrack(t); } catch (Exception ignored) {}
            showSubtitleText(null);
            return false;
        }
        String want = desiredSubtitleLang();
        String other = "es".equals(want) ? "en" : "es";
        // Externo exacto o sin idioma (mismo nombre) primero.
        List<Cue> ext = externalSubs.get(want);
        if (ext == null || ext.isEmpty()) ext = externalSubs.get("");
        if (subtitleMode == 0 && (ext == null || ext.isEmpty()))
            ext = externalSubs.get(other);
        List<Integer> tracks = embeddedTextTracks();
        int embedded = -1;
        for (int t : tracks) if (want.equals(embeddedTrackLang(t))) { embedded = t; break; }
        if (embedded < 0 && subtitleMode == 0)
            for (int t : tracks) if (other.equals(embeddedTrackLang(t))) { embedded = t; break; }
        if (embedded < 0 && subtitleMode == 0 && !tracks.isEmpty())
            embedded = tracks.get(0);
        if (ext != null && !ext.isEmpty()) {
            for (int t : tracks)
                try { player.deselectTrack(t); } catch (Exception ignored) {}
            boolean wasActive = activeExternalCues == ext;
            activeExternalCues = ext;
            if (!wasActive) {
                ui.removeCallbacks(subtitleTicker);
                ui.post(subtitleTicker);
            } else updateExternalSubtitle();
            return true;
        }
        activeExternalCues = null;
        ui.removeCallbacks(subtitleTicker);
        if (embedded >= 0 && player != null && prepared) {
            for (int t : tracks) {
                try {
                    if (t == embedded) player.selectTrack(t);
                    else player.deselectTrack(t);
                } catch (Exception ignored) {}
            }
            return true;
        }
        showSubtitleText(null);
        return false;
    }
    private void updateExternalSubtitle() {
        if (activeExternalCues == null || player == null || !prepared) return;
        int pos;
        try {
            pos = seekHoldTarget >= 0 ? seekHoldTarget
                    : player.getCurrentPosition();
        } catch (Exception e) { return; }
        List<Cue> cues = activeExternalCues;
        int lo = 0, hi = cues.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) / 2;
            if (cues.get(mid).start <= pos) { found = mid; lo = mid + 1; }
            else hi = mid - 1;
        }
        if (found >= 0 && pos <= cues.get(found).end)
            showSubtitleText(cues.get(found).text);
        else showSubtitleText(null);
    }
    /** Busca .srt/.vtt con el mismo nombre del video (y variantes
     *  .es/.en) en su misma carpeta: archivo fisico si la ruta se
     *  conoce y MediaStore.Files por nombre+carpeta. */
    private void loadExternalSubtitles(String uri) {
        externalSubsUri = uri;
        externalSubsLoading = true;
        new Thread(() -> {
            java.util.Map<String, List<Cue>> found = new java.util.HashMap<>();
            try {
                String display = null, rel = null, data = null;
                try (Cursor c = getContentResolver().query(Uri.parse(uri),
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME,
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                MediaStore.MediaColumns.DATA},
                        null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        display = c.getString(0);
                        rel = c.getString(1);
                        data = c.getString(2);
                    }
                } catch (Exception ignored) {}
                if (display == null) display = titleFromUri(Uri.parse(uri)) + ".mp4";
                String base = Videos.stripExt(display);
                java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
                for (String ext : new String[]{".srt", ".vtt"}) {
                    names.put(base + ext, "");
                    for (String suf : new String[]{"es", "esp", "spa", "spanish", "español"})
                        names.put(base + "." + suf + ext, "es");
                    for (String suf : new String[]{"en", "eng", "english", "inglés", "ingles"})
                        names.put(base + "." + suf + ext, "en");
                }
                // 1) archivo fisico junto al video
                if (data != null) {
                    java.io.File dir = new java.io.File(data).getParentFile();
                    if (dir != null) for (java.util.Map.Entry<String, String> e
                            : names.entrySet()) {
                        if (found.containsKey(e.getValue())) continue;
                        java.io.File f = new java.io.File(dir, e.getKey());
                        if (f.isFile()) {
                            List<Cue> cues = parseSubtitles(readTextFile(f));
                            if (!cues.isEmpty()) found.put(e.getValue(), cues);
                        }
                    }
                }
                // 2) MediaStore.Files por nombre (y carpeta si se sabe)
                if (found.size() < 3) {
                    StringBuilder ph = new StringBuilder();
                    List<String> args = new ArrayList<>();
                    for (String n : names.keySet()) {
                        if (ph.length() > 0) ph.append(",");
                        ph.append("?"); args.add(n);
                    }
                    String sel = MediaStore.MediaColumns.DISPLAY_NAME
                            + " IN (" + ph + ")";
                    if (rel != null && !rel.isEmpty()) {
                        sel += " AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?";
                        args.add(rel);
                    }
                    try (Cursor c = getContentResolver().query(
                            MediaStore.Files.getContentUri("external"),
                            new String[]{android.provider.OpenableColumns.DISPLAY_NAME,
                                    MediaStore.MediaColumns._ID},
                            sel, args.toArray(new String[0]), null)) {
                        if (c != null) while (c.moveToNext()) {
                            String lang = names.get(c.getString(0));
                            if (lang == null || found.containsKey(lang)) continue;
                            Uri su = android.content.ContentUris.withAppendedId(
                                    MediaStore.Files.getContentUri("external"),
                                    c.getLong(1));
                            try (java.io.InputStream in =
                                    getContentResolver().openInputStream(su)) {
                                if (in != null) {
                                    List<Cue> cues = parseSubtitles(readTextStream(in));
                                    if (!cues.isEmpty()) found.put(lang, cues);
                                }
                            } catch (Exception ignored) {}
                        }
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
            ui.post(() -> {
                if (!uri.equals(externalSubsUri)) return;
                externalSubsLoading = false;
                externalSubs.clear();
                externalSubs.putAll(found);
                applySubtitleSelection();
            });
        }, "external-subs").start();
    }
    private String readTextFile(java.io.File f) throws Exception {
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            return readTextStream(in);
        }
    }
    private String readTextStream(java.io.InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        String t = new String(bos.toByteArray(), "UTF-8");
        if (t.contains("\uFFFD"))
            t = new String(bos.toByteArray(), "ISO-8859-1");
        return t.replace("\uFEFF", "");
    }
    private static int parseCueTime(String t) {
        try {
            t = t.trim().replace(',', '.');
            String[] p = t.split(":");
            double sec = Double.parseDouble(p[p.length - 1]);
            int min = p.length > 1 ? Integer.parseInt(p[p.length - 2]) : 0;
            int hr = p.length > 2 ? Integer.parseInt(p[p.length - 3]) : 0;
            return (int) Math.round(((hr * 60 + min) * 60 + sec) * 1000);
        } catch (Exception e) { return -1; }
    }
    private List<Cue> parseSubtitles(String content) {
        List<Cue> out = new ArrayList<>();
        if (content == null) return out;
        java.util.regex.Pattern time = java.util.regex.Pattern.compile(
                "(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3}|\\d{1,2}:\\d{2}[,.]\\d{1,3})"
                        + "\\s*-->\\s*"
                        + "(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3}|\\d{1,2}:\\d{2}[,.]\\d{1,3})");
        for (String block : content.split("\\r?\\n\\r?\\n")) {
            String[] lines = block.split("\\r?\\n");
            for (int i = 0; i < lines.length; i++) {
                java.util.regex.Matcher m = time.matcher(lines[i]);
                if (!m.find()) continue;
                Cue cue = new Cue();
                cue.start = parseCueTime(m.group(1));
                cue.end = parseCueTime(m.group(2));
                StringBuilder txt = new StringBuilder();
                for (int j = i + 1; j < lines.length; j++) {
                    String line = lines[j].replaceAll("<[^>]+>", "")
                            .replaceAll("\\{\\\\[^}]+\\}", "").trim();
                    if (!line.isEmpty()) {
                        if (txt.length() > 0) txt.append("\n");
                        txt.append(line);
                    }
                }
                cue.text = txt.toString();
                if (cue.start >= 0 && cue.end > cue.start && !cue.text.isEmpty())
                    out.add(cue);
                break;
            }
        }
        out.sort((a, b) -> Integer.compare(a.start, b.start));
        return out;
    }

    // ---- v54: códecs y pista de audio ----
    private List<TrackProbe> probeUriSync(String uri) {
        List<TrackProbe> out = new ArrayList<>();
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(this, Uri.parse(uri), null);
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                TrackProbe t = new TrackProbe();
                t.index = i;
                t.mime = f.containsKey(MediaFormat.KEY_MIME)
                        ? String.valueOf(f.getString(MediaFormat.KEY_MIME)) : "";
                t.audio = t.mime.startsWith("audio/");
                t.video = t.mime.startsWith("video/");
                t.text = t.mime.startsWith("text/")
                        || t.mime.contains("subrip") || t.mime.contains("ttml")
                        || t.mime.contains("vtt") || t.mime.contains("tx3g");
                try { t.lang = f.containsKey(MediaFormat.KEY_LANGUAGE)
                        ? String.valueOf(f.getString(MediaFormat.KEY_LANGUAGE)) : ""; }
                catch (Exception ignored) {}
                try { if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                    t.channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); } catch (Exception ignored) {}
                try { if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                    t.sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); } catch (Exception ignored) {}
                try { if (f.containsKey(MediaFormat.KEY_WIDTH))
                    t.width = f.getInteger(MediaFormat.KEY_WIDTH); } catch (Exception ignored) {}
                try { if (f.containsKey(MediaFormat.KEY_HEIGHT))
                    t.height = f.getInteger(MediaFormat.KEY_HEIGHT); } catch (Exception ignored) {}
                try { if (f.containsKey(MediaFormat.KEY_BIT_RATE))
                    t.bitrate = f.getInteger(MediaFormat.KEY_BIT_RATE); } catch (Exception ignored) {}
                out.add(t);
            }
        } catch (Exception ignored) {
        } finally { try { ex.release(); } catch (Exception ignored) {} }
        return out;
    }

    private void probeCurrentAsync(String uri) {
        new Thread(() -> {
            List<TrackProbe> found = probeUriSync(uri);
            ui.post(() -> {
                if (!uri.equals(probeUri)) return;
                probeTracks = found;
                applyAudioSelection();
                applySubtitleSelection(); // v55 ya se sabe idioma audio
            });
        }, "codec-probe").start();
    }

    private List<TrackProbe> audioProbes() {
        List<TrackProbe> out = new ArrayList<>();
        for (TrackProbe t : probeTracks) if (t.audio) out.add(t);
        return out;
    }

    private static String codecName(String mime) {
        if (mime == null) return "-";
        switch (mime) {
            case "video/avc": return "H.264 (video/avc)";
            case "video/hevc": return "HEVC/H.265 (video/hevc)";
            case "video/mp4v-es": return "MPEG-4 (video/mp4v-es)";
            case "audio/mp4a-latm": return "AAC (audio/mp4a-latm)";
            case "audio/mpeg": return "MP3 (audio/mpeg)";
            case "audio/ac3": return "Dolby AC-3 (audio/ac3)";
            case "audio/eac3": return "Dolby E-AC-3 (audio/eac3)";
            case "audio/vnd.dts": return "DTS (audio/vnd.dts)";
            case "audio/vnd.dts.hd": return "DTS-HD (audio/vnd.dts.hd)";
            case "audio/x-dts": case "audio/dts":
                return "DTS (" + mime + ")";
            case "audio/vnd.dolby.mlp": return "Dolby TrueHD (audio/vnd.dolby.mlp)";
            case "audio/truehd": return "Dolby TrueHD (audio/truehd)";
            case "audio/raw": return "PCM (audio/raw)";
            case "audio/alac": return "Apple Lossless ALAC (audio/alac)";
            case "audio/opus": return "Opus (audio/opus)";
            case "audio/vorbis": return "Vorbis (audio/vorbis)";
            case "audio/flac": return "FLAC (audio/flac)";
            case "audio/amr-wb": return "AMR-WB (audio/amr-wb)";
            case "audio/amr-nb": return "AMR-NB (audio/amr-nb)";
            default: return mime.isEmpty() ? "-" : mime;
        }
    }

    private List<String> codecDetailLines() {
        List<String> lines = new ArrayList<>();
        int videos = 0, audios = 0;
        for (TrackProbe t : probeTracks) {
            if (t.video) videos++;
            if (t.audio) audios++;
        }
        lines.add("Pistas: " + probeTracks.size()
                + " (video " + videos + ", audio " + audios + ")");
        for (TrackProbe t : probeTracks) {
            if (t.video) {
                lines.add("Códec de video: " + codecName(t.mime)
                        + (t.width > 0 ? " " + t.width + "x" + t.height : ""));
            } else if (t.audio) {
                StringBuilder sb = new StringBuilder("Códec de audio: ")
                        .append(codecName(t.mime));
                if (t.channels > 0) sb.append(", ").append(t.channels)
                        .append(t.channels == 1 ? " canal" : " canales");
                if (t.sampleRate > 0) sb.append(", ").append(t.sampleRate).append(" Hz");
                if (t.bitrate > 0) sb.append(", ").append(t.bitrate / 1000).append(" kbps");
                if (t.lang != null && !t.lang.isEmpty() && !"und".equals(t.lang))
                    sb.append(", ").append(t.lang);
                if (isSurroundCodec(t.mime))
                    sb.append(hasAudioDecoder(t.mime)
                            ? ", decodificador en el teléfono: sí"
                            : ", decodificador en el teléfono: NO");
                lines.add(sb.toString());
            }
        }
        if (audios == 0) lines.add("Audio: sin pista de audio en el archivo");
        return lines;
    }

    /** v56: audio típico de MKV grabado de otro archivo. MediaPlayer
     *  en muchos Xiaomi selecciona la pista DTS/AC-3 pero se queda
     *  mudo; por eso no basta con que haya pista seleccionada. */
    private static boolean isSurroundCodec(String mime) {
        return mime != null && (mime.contains("dts")
                || "audio/ac3".equals(mime) || "audio/eac3".equals(mime)
                || mime.contains("truehd") || mime.contains("dolby.mlp"));
    }
    private static boolean isDtsCodec(String mime) {
        return mime != null && (mime.contains("dts")
                || mime.contains("truehd") || mime.contains("dolby.mlp"));
    }
    private boolean hasAudioDecoder(String mime) {
        try {
            MediaFormat f = MediaFormat.createAudioFormat(mime, 48000, 2);
            return new MediaCodecList(MediaCodecList.REGULAR_CODECS)
                    .findDecoderForFormat(f) != null;
        } catch (Exception e) { return false; }
    }
    private void deselectPlayerAudio() {
        if (player == null) return;
        for (int t : playerAudioTrackIndexes())
            try { player.deselectTrack(t); } catch (Exception ignored) {}
    }

    private int audioScore(TrackProbe t) {
        int score;
        if ("audio/mp4a-latm".equals(t.mime)) score = 100;
        else if ("audio/mpeg".equals(t.mime)) score = 90;
        else if ("audio/vorbis".equals(t.mime)) score = 80;
        else if ("audio/opus".equals(t.mime)) score = 70;
        else if ("audio/flac".equals(t.mime)) score = 65;
        else if (t.mime.startsWith("audio/amr")) score = 60;
        else if ("audio/ac3".equals(t.mime) || "audio/eac3".equals(t.mime)) score = 50;
        else if (isSurroundCodec(t.mime)) score = 45; // DTS/TrueHD de MKV
        else if ("audio/alac".equals(t.mime)) score = 40;
        else score = 10;
        return score + t.channels * 2 + t.sampleRate / 10000;
    }

    private List<Integer> playerAudioTrackIndexes() {
        List<Integer> out = new ArrayList<>();
        if (player == null) return out;
        try {
            MediaPlayer.TrackInfo[] tracks = player.getTrackInfo();
            if (tracks != null) for (int i = 0; i < tracks.length; i++)
                if (tracks[i].getTrackType()
                        == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) out.add(i);
        } catch (Exception ignored) {}
        return out;
    }

    /** Elige la mejor pista de audio (AAC primero; a igualdad, más
     *  canales/muestreo y la última, que en grabaciones de iPhone
     *  suele ser la del micrófono si la primera viene muda). Si el
     *  MediaPlayer no seleccionó ninguna pero el archivo sí trae
     *  audio, intenta decodificarla aparte (AC-3/E-AC-3/ALAC/Opus)
     *  y si ni eso se puede, avisa el códec en vez de silencio. */
    private void applyAudioSelection() {
        if (audioSelectionApplied || player == null || !prepared
                || probeTracks.isEmpty()) return;
        audioSelectionApplied = true;
        List<TrackProbe> audios = audioProbes();
        if (audios.isEmpty()) {
            if (!audioNoticeShown) {
                audioNoticeShown = true;
                Toast.makeText(this, "Este vídeo no trae pista de audio "
                        + "(revisa Detalles: códecs y pistas)",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
        int best = 0;
        for (int i = 1; i < audios.size(); i++)
            if (audioScore(audios.get(i)) >= audioScore(audios.get(best))) best = i;
        List<Integer> playerTracks = playerAudioTrackIndexes();
        int selected = -1;
        try { selected = player.getSelectedTrack(
                MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO); }
        catch (Exception ignored) {}
        TrackProbe bestTrack = audios.get(best);
        // v56 MKV: DTS/AC-3/E-AC-3/TrueHD. Aunque MediaPlayer diga
        // que seleccionó la pista puede quedarse mudo; si el
        // teléfono trae decodificador MediaCodec, se decodifica
        // aparte y se deselecciona el audio de MediaPlayer (sin eco).
        if (isSurroundCodec(bestTrack.mime)) {
            if (hasAudioDecoder(bestTrack.mime)) {
                deselectPlayerAudio();
                startAudioFallback(bestTrack);
                return;
            }
            if (isDtsCodec(bestTrack.mime)) {
                // Sin decodificador DTS/TrueHD no hay forma de oírlo
                // en esta app: aviso claro nombrando el códec.
                deselectPlayerAudio();
                showUnsupportedAudio(bestTrack.mime);
                return;
            }
            // AC-3/E-AC-3 sin decodificador listado: se deja que
            // MediaPlayer lo intente (algunos fabricantes lo decodifican).
        }
        if (best < playerTracks.size()
                && (audios.size() > 1 || selected < 0)) {
            try {
                player.selectTrack(playerTracks.get(best));
                selected = player.getSelectedTrack(
                        MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO);
            } catch (Exception ignored) {}
        }
        if (selected < 0) startAudioFallback(bestTrack);
    }

    private void audioDialog() {
        if (probeTracks.isEmpty() && !uris.isEmpty())
            probeTracks = probeUriSync(uris.get(index));
        List<TrackProbe> audios = audioProbes();
        if (audios.isEmpty()) {
            showColored(new AlertDialog.Builder(this).setTitle("Audio")
                    .setMessage("Este vídeo no trae pista de audio en el "
                            + "archivo, por eso no se escucha. En Detalles "
                            + "se ven los códecs y pistas que sí trae.")
                    .setPositiveButton("OK", null).create());
            return;
        }
        List<Integer> playerTracks = playerAudioTrackIndexes();
        int selected = -1;
        try { if (player != null) selected = player.getSelectedTrack(
                MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO); }
        catch (Exception ignored) {}
        String[] labels = new String[audios.size()];
        int checked = -1;
        for (int i = 0; i < audios.size(); i++) {
            TrackProbe t = audios.get(i);
            labels[i] = "Pista " + (i + 1) + ": " + codecName(t.mime)
                    + (t.channels > 0 ? ", " + t.channels + " canal(es)" : "")
                    + (t.sampleRate > 0 ? ", " + t.sampleRate + " Hz" : "")
                    + (t.lang != null && !t.lang.isEmpty() && !"und".equals(t.lang)
                            ? ", " + t.lang : "");
            if (i < playerTracks.size() && playerTracks.get(i) == selected) checked = i;
            if (fallbackExtractorTrack == t.index) checked = i;
        }
        menuDialog("Audio", labels, checked, which -> {
            TrackProbe t = audios.get(which);
            stopAudioFallback();
            if (isSurroundCodec(t.mime) && hasAudioDecoder(t.mime)) {
                deselectPlayerAudio();
                startAudioFallback(t);
                scheduleHide();
                return;
            }
            if (isDtsCodec(t.mime) && !hasAudioDecoder(t.mime)) {
                deselectPlayerAudio();
                showUnsupportedAudio(t.mime);
                scheduleHide();
                return;
            }
            boolean ok = false;
            if (which < playerTracks.size() && player != null && prepared) {
                try { player.selectTrack(playerTracks.get(which)); ok = true; }
                catch (Exception ignored) {}
            }
            if (!ok) startAudioFallback(t);
            scheduleHide();
        });
    }

    private void startAudioFallback(TrackProbe t) {
        if (t == null || uris.isEmpty() || player == null) return;
        stopAudioFallback();
        fallbackExtractorTrack = t.index;
        audioFallback = new AudioFallback(uris.get(index), t, player);
        audioFallback.start();
    }

    private void stopAudioFallback() {
        if (audioFallback != null) {
            audioFallback.stopFallback();
            audioFallback = null;
        }
        fallbackExtractorTrack = -1;
    }

    private void showUnsupportedAudio(String mime) {
        if (isFinishing() || audioNoticeShown) return;
        audioNoticeShown = true;
        try {
            showColored(new AlertDialog.Builder(this).setTitle("Audio no compatible")
                    .setMessage("El vídeo se ve, pero su sonido viene en "
                            + codecName(mime) + " y este teléfono no lo "
                            + "puede decodificar en esta app, por eso no "
                            + "se escucha. En Detalles queda el códec "
                            + "exacto para reportarlo.")
                    .setNegativeButton("Seguir sin sonido", null)
                    .setPositiveButton("Abrir con otro reproductor",
                            (d, w) -> openWithOther()).create());
        } catch (Exception ignored) {}
    }

    /** Decodifica aparte una pista que MediaPlayer no seleccionó
     *  (p.ej. AC-3/E-AC-3/ALAC/Opus si el teléfono trae decodificador)
     *  y la sincroniza a grandes rasgos con la posición del vídeo.
     *  Solo corre en ese caso; el audio normal no se toca. */
    private class AudioFallback extends Thread {
        private final String uri;
        private final TrackProbe probe;
        private final MediaPlayer owner;
        volatile boolean stopped = false;
        AudioFallback(String uri, TrackProbe probe, MediaPlayer owner) {
            super("audio-fallback");
            this.uri = uri; this.probe = probe; this.owner = owner;
        }
        void stopFallback() { stopped = true; interrupt(); }
        @Override public void run() {
            MediaExtractor ex = null;
            MediaCodec codec = null;
            AudioTrack track = null;
            try {
                ex = new MediaExtractor();
                ex.setDataSource(PlayerActivity.this, Uri.parse(uri), null);
                ex.selectTrack(probe.index);
                MediaFormat format = ex.getTrackFormat(probe.index);
                // v56: decodificador exacto para el formato (DTS/
                // AC-3/E-AC-3 traen csd en el MediaFormat del MKV);
                // createDecoderByType a secas puede dar uno que no
                // acepta esa configuración.
                String decName = null;
                try {
                    decName = new MediaCodecList(
                            MediaCodecList.REGULAR_CODECS)
                            .findDecoderForFormat(format);
                } catch (Exception ignored) {}
                if (decName != null) codec = MediaCodec.createByCodecName(decName);
                else codec = MediaCodec.createDecoderByType(probe.mime);
                codec.configure(format, null, null, 0);
                codec.start();
                int pos = 0;
                try { pos = owner.getCurrentPosition(); } catch (Exception ignored) {}
                ex.seekTo(pos * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean inputDone = false;
                int outChans = 2;
                int outEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT;
                long lastPtsMs = -1;
                byte[] pending = null;
                int pendingOff = 0;
                while (!stopped && player == owner) {
                    boolean playing = false;
                    int cur = -1;
                    try { playing = owner.isPlaying(); cur = owner.getCurrentPosition(); }
                    catch (Exception ignored) { break; }
                    if (!playing) {
                        if (track != null) { try { track.pause(); } catch (Exception ignored) {} }
                        Thread.sleep(120);
                        continue;
                    }
                    if (track != null) {
                        try {
                            track.setPlaybackParams(new PlaybackParams().setSpeed(speed));
                            track.play();
                        } catch (Exception ignored) {}
                    }
                    if (cur >= 0 && lastPtsMs >= 0
                            && Math.abs(cur - lastPtsMs) > 2500) {
                        ex.seekTo(cur * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        try { codec.flush(); } catch (Exception ignored) {}
                        if (track != null) {
                            try { track.pause(); track.flush(); track.play(); }
                            catch (Exception ignored) {}
                        }
                        pending = null; pendingOff = 0; inputDone = false;
                        lastPtsMs = cur;
                        continue;
                    }
                    if (pending != null && track != null) {
                        int written = track.write(pending, pendingOff,
                                pending.length - pendingOff,
                                AudioTrack.WRITE_NON_BLOCKING);
                        if (written > 0) pendingOff += written;
                        if (pendingOff >= pending.length) { pending = null; pendingOff = 0; }
                        else { Thread.sleep(15); continue; }
                    }
                    if (!inputDone) {
                        int inIdx = codec.dequeueInputBuffer(10000);
                        if (inIdx >= 0) {
                            java.nio.ByteBuffer in = codec.getInputBuffer(inIdx);
                            int size = in == null ? -1 : ex.readSampleData(in, 0);
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size,
                                        ex.getSampleTime(), 0);
                                ex.advance();
                            }
                        }
                    }
                    int outIdx = codec.dequeueOutputBuffer(info, 10000);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat out = codec.getOutputFormat();
                        int rate = out.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                                ? out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                : Math.max(8000, probe.sampleRate);
                        int chans = out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                                ? out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                : Math.max(1, probe.channels);
                        outChans = chans;
                        try {
                            if (out.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                outEncoding = out.getInteger(
                                        MediaFormat.KEY_PCM_ENCODING);
                        } catch (Exception ignored) {}
                        if (track != null) {
                            try { track.pause(); track.flush(); track.release(); }
                            catch (Exception ignored) {}
                        }
                        int mask = chans >= 2
                                ? android.media.AudioFormat.CHANNEL_OUT_STEREO
                                : android.media.AudioFormat.CHANNEL_OUT_MONO;
                        int minBuf = AudioTrack.getMinBufferSize(rate, mask,
                                android.media.AudioFormat.ENCODING_PCM_16BIT);
                        track = new AudioTrack.Builder()
                                .setAudioAttributes(new AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build())
                                .setAudioFormat(new android.media.AudioFormat.Builder()
                                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                                        .setSampleRate(rate)
                                        .setChannelMask(mask).build())
                                .setBufferSizeInBytes(Math.max(minBuf, rate))
                                .setTransferMode(AudioTrack.MODE_STREAM)
                                .build();
                        try {
                            track.setPlaybackParams(new PlaybackParams().setSpeed(speed));
                            track.play();
                        } catch (Exception ignored) {}
                    } else if (outIdx >= 0) {
                        if (info.size > 0 && track != null) {
                            java.nio.ByteBuffer out = codec.getOutputBuffer(outIdx);
                            if (out != null) {
                                byte[] raw = new byte[info.size];
                                out.position(info.offset);
                                out.limit(info.offset + info.size);
                                out.get(raw);
                                // v56: 5.1/7.1 o PCM float -> estéreo
                                // PCM16, si no el AudioTrack estéreo
                                // reproduce los canales entrelazados
                                // como ruido/velocidad rara.
                                pending = downmixToStereo(raw, outChans,
                                        outEncoding);
                                pendingOff = 0;
                                lastPtsMs = info.presentationTimeUs / 1000;
                            }
                        }
                        boolean eos = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        codec.releaseOutputBuffer(outIdx, false);
                        if (eos) break;
                    }
                }
            } catch (Exception e) {
                if (!stopped && player == owner)
                    ui.post(() -> showUnsupportedAudio(probe.mime));
            } finally {
                if (track != null) {
                    try { track.pause(); track.flush(); track.stop(); track.release(); }
                    catch (Exception ignored) {}
                }
                if (codec != null) {
                    try { codec.stop(); } catch (Exception ignored) {}
                    try { codec.release(); } catch (Exception ignored) {}
                }
                if (ex != null) { try { ex.release(); } catch (Exception ignored) {} }
            }
        }
    }

    /** v56: mezcla PCM multicanal (5.1/7.1 de DTS/AC-3) o float a
     *  estéreo PCM16 para el AudioTrack. Orden típico FL FR FC LFE
     *  BL BR (SL SR en 7.1 se suman a su lado). */
    private static byte[] downmixToStereo(byte[] in, int chans, int encoding) {
        boolean isFloat = encoding
                == android.media.AudioFormat.ENCODING_PCM_FLOAT;
        if (chans <= 2 && !isFloat) return in;
        int bps = isFloat ? 4 : 2;
        int frame = Math.max(1, chans) * bps;
        int frames = in.length / frame;
        if (frames <= 0) return in;
        java.nio.ByteBuffer src = java.nio.ByteBuffer.wrap(in)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        byte[] out = new byte[frames * 4];
        java.nio.ByteBuffer dst = java.nio.ByteBuffer.wrap(out)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < frames; i++) {
            float[] s = new float[Math.max(1, chans)];
            for (int c = 0; c < chans; c++) {
                int off = i * frame + c * bps;
                s[c] = isFloat ? src.getFloat(off)
                        : src.getShort(off) / 32768f;
            }
            float l = s[0], r = chans > 1 ? s[1] : s[0];
            if (chans > 2) { l += 0.7f * s[2]; r += 0.7f * s[2]; }
            if (chans > 5) { l += 0.5f * s[4]; r += 0.5f * s[5]; }
            if (chans > 7) { l += 0.4f * s[6]; r += 0.4f * s[7]; }
            dst.putShort((short) (Math.max(-1f, Math.min(1f, l)) * 32767));
            dst.putShort((short) (Math.max(-1f, Math.min(1f, r)) * 32767));
        }
        return out;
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
        if (probeTracks.isEmpty() && !uris.isEmpty())
            probeTracks = probeUriSync(uris.get(index));
        List<String> lineList = new ArrayList<>();
        lineList.add("Título: " + titles.get(index));
        lineList.add("Día y hora: " + fecha);
        lineList.add("Tipo: " + tipo);
        lineList.add("Duración: " + dur);
        lineList.add("Resolución: " + resW + "x" + resH);
        lineList.add("Tamaño: " + tamano);
        lineList.addAll(codecDetailLines());
        lineList.add("Ruta: " + ruta);
        String[] lines = lineList.toArray(new String[0]);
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
            // v57: captura en la resolución original del vídeo
            // (con tope 4K para no agotar memoria), no a tamaño vista.
            Bitmap bmp = (videoW > 0 && videoH > 0
                    && (long) videoW * videoH <= 3840L * 2160L)
                    ? texture.getBitmap(videoW, videoH)
                    : texture.getBitmap();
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
