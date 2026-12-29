package com.creepyaea.lgvideoplayer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lista de vídeos según las fotos/vídeo de Tadeo (v14): barra pizarra con
 * claqueta azul, caja «Videos» desplegable, iconos de vista/orden/compartir
 * con triangulito en la esquina, fondo blanco, secciones turquesa (#, A, B…),
 * filas con miniatura a la izquierda, título turquesa en cursiva, duración
 * debajo e iconos círculo/SD a la derecha. Menús blancos en Olde English
 * (Cuadrícula/Lista/Carpeta y Título/Fecha/Tamaño/Tipo) y selección para
 * compartir con «Selec. todo» y barra Cancelar/Compartir.
 */
public class MainActivity extends Activity {
    static final int SLATE = 0xFF3A4149, TURQ = 0xFF2FA8BE, TURQ_D = 0xFF1E8CA0;
    // v21: títulos externos en Branda, rojo con contorno azul claro
    static final int TITLE_RED = 0xFFFF1A1A, TITLE_OUTLINE = 0xFF6EC6FF;
    // v27: fondo general amarillo muy claro, rellena toda la interfaz
    static final int APP_BG = 0xFFFFF8D6;
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private List<Videos.Item> all = new ArrayList<>();
    private List<Videos.Item> shown = new ArrayList<>();
    private int scope = 0;          // 0 Videos 1 Carpetas 2 Recientes 3 Favoritos
    private int viewMode = 1;       // 0 Cuadrícula 1 Lista 2 Carpeta
    private int sort = 0;           // 0 Título 1 Fecha 2 Tamaño 3 Tipo
    private String openFolder = null;
    private boolean selecting = false;
    // v27: álbumes/carpetas ocultos (clave volumen|nombre) + mostrarlos
    private final Set<String> hiddenFolders = new HashSet<>();
    private boolean showHidden = false;
    private final Set<Long> selected = new HashSet<>();
    private Typeface olde;
    private Typeface branda;        // v21: fuente de los títulos externos
    private Typeface gothik;        // v49: Vampire Wars en opciones de menú
    private int internalUsedPct = -1; // v21: % usado del almacenamiento interno

    private FrameLayout rootFrame;
    private LinearLayout root, topBar, bottomBar;
    private FrameLayout body;
    private TextView spinnerLabel, emptyView, countView, shareBtn;
    private CheckBoxView selectAllBox;
    private TextView toastView;
    private boolean animateBody = false;
    private boolean cubeReverse = false; // v17: cubo invertido al regresar/retroceder
    private boolean returningFromPlayer = false;
    private boolean cascadeNext = false; // v16 cascada solo al cambiar de pantalla

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private SharedPreferences prefs() { return getSharedPreferences("prefs", MODE_PRIVATE); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { olde = Typeface.createFromAsset(getAssets(), "fonts/OldeEnglish.ttf"); }
        catch (Exception e) { olde = Typeface.DEFAULT; }
        try { branda = Typeface.createFromAsset(getAssets(), "fonts/Branda.ttf"); }
        catch (Exception e) { branda = Typeface.DEFAULT; }
        // v49: opciones de menú/diálogo en Vampire Wars (la última
        // fuente que mandó Tadeo; no Olde English). Títulos se quedan
        // en Olde English como ya se veían.
        try { gothik = Typeface.createFromAsset(getAssets(), "fonts/Vampire_Wars.ttf"); }
        catch (Exception e) { gothik = olde; }
        updateInternalUsedPct(); // v21
        SharedPreferences p = prefs();
        viewMode = p.getInt("viewMode", p.getBoolean("grid", false) ? 0 : 1);
        sort = p.getInt("sort14", 0);
        hiddenFolders.addAll(p.getStringSet("hiddenFolders", new HashSet<>()));
        showHidden = p.getBoolean("showHidden", false);
        applyBarColors();
        buildUi();
        // v15: el manifiesto activa enableOnBackInvokedCallback; sin registrar
        // el callback, Android 13+ se salta onBackPressed y cierra la app
        // (por eso retroceso en selección salía). Se registra aquí.
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        ensurePermission();
        Videos.syncFavorites(this); // v52
        Videos.onScanDone = () -> { if (hasPermission()) reload(); }; // v53
    }

    @Override protected void onResume() {
        super.onResume();
        // v17: al regresar del reproductor, la lista entra con cubo invertido
        if (returningFromPlayer) {
            returningFromPlayer = false;
            animateBody = true; cubeReverse = true;
        }
        applyBarColors();
        updateInternalUsedPct(); // v21: refrescar el % al volver a la lista
        if (hasPermission()) reload();
    }

    /** v21: porcentaje usado del almacenamiento interno del dispositivo
     *  (volumen primario), para dibujarlo dentro del círculo. */
    private void updateInternalUsedPct() {
        try {
            java.io.File dir = null;
            android.os.storage.StorageManager sm = (android.os.storage.StorageManager)
                    getSystemService(STORAGE_SERVICE);
            if (sm != null && sm.getPrimaryStorageVolume() != null)
                dir = sm.getPrimaryStorageVolume().getDirectory();
            if (dir == null) dir = android.os.Environment.getDataDirectory();
            android.os.StatFs st = new android.os.StatFs(dir.getAbsolutePath());
            long total = st.getTotalBytes();
            long avail = st.getAvailableBytes();
            if (total > 0) {
                long used = total - avail;
                internalUsedPct = (int) Math.max(0, Math.min(100,
                        Math.round(100.0 * used / total)));
            }
        } catch (Exception ignored) { /* se queda el último valor conocido */ }
    }

    /** v17: barra de estado/navegación color pizarra (no el color verde
     *  del tema/navbar de su teléfono) y contenido bajo los insets. */
    private void applyBarColors() {
        try {
            getWindow().setStatusBarColor(SLATE);
            getWindow().setNavigationBarColor(SLATE);
            getWindow().setDecorFitsSystemWindows(false);
        } catch (Exception ignored) {}
    }

    private boolean hasPermission() {
        if (!true) // Android 10-12
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                == PackageManager.PERMISSION_GRANTED
                || (android.os.Build.VERSION.SDK_INT >= 34 && checkSelfPermission(
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                        == PackageManager.PERMISSION_GRANTED);
    }

    private void ensurePermission() {
        if (hasPermission()) return;
        if (!true) // Android 10-12
            requestPermissions(true
                    ? new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}
                    : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        else requestPermissions(android.os.Build.VERSION.SDK_INT >= 34
                ? new String[]{Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}
                : new String[]{Manifest.permission.READ_MEDIA_VIDEO}, 7);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] perms, int[] res) {
        super.onRequestPermissionsResult(rc, perms, res);
        if (hasPermission()) reload();
        else showEmpty("Sin permiso para ver vídeos.\nConcede el acceso a vídeos para continuar.");
    }

    // ---------- iconos dibujados (imitación, sin assets LG) ----------
    class IconView extends View {
        final String kind; final boolean corner;
        IconView(String kind, boolean corner) { super(MainActivity.this); this.kind = kind; this.corner = corner; }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = w / 2f, cy = h / 2f, s = Math.min(w, h);
            switch (kind) {
                case "clapper": {
                    // cuerpo azul con play blanco
                    p.setColor(0xFF1E9BE0);
                    c.drawRoundRect(new RectF(cx - s*.38f, cy - s*.05f, cx + s*.38f, cy + s*.38f), s*.06f, s*.06f, p);
                    p.setColor(Color.WHITE);
                    Path play = new Path();
                    play.moveTo(cx - s*.10f, cy + s*.03f); play.lineTo(cx - s*.10f, cy + s*.30f);
                    play.lineTo(cx + s*.16f, cy + s*.165f); play.close();
                    c.drawPath(play, p);
                    // tapa de claqueta a rayas, inclinada
                    c.save(); c.rotate(-8, cx - s*.38f, cy - s*.08f);
                    for (int i = 0; i < 5; i++) {
                        p.setColor(i % 2 == 0 ? Color.BLACK : Color.WHITE);
                        float x0 = cx - s*.38f + i * s*.152f;
                        Path stripe = new Path();
                        stripe.moveTo(x0, cy - s*.08f); stripe.lineTo(x0 + s*.07f, cy - s*.30f);
                        stripe.lineTo(x0 + s*.152f + s*.07f, cy - s*.30f); stripe.lineTo(x0 + s*.152f, cy - s*.08f);
                        stripe.close(); c.drawPath(stripe, p);
                    }
                    c.restore();
                    break;
                }
                case "grid": {
                    p.setColor(Color.WHITE);
                    float q = s*.20f, gap = s*.09f, x0 = cx - q - gap/2, y0 = cy - q - gap/2;
                    for (int r = 0; r < 2; r++) for (int col = 0; col < 2; col++)
                        c.drawRect(x0 + col*(q+gap), y0 + r*(q+gap), x0 + col*(q+gap)+q, y0 + r*(q+gap)+q, p);
                    break;
                }
                case "sort": {
                    p.setColor(Color.WHITE); p.setStrokeWidth(s*.075f); p.setStrokeCap(Paint.Cap.ROUND);
                    float x0 = cx - s*.34f;
                    c.drawLine(x0, cy - s*.24f, cx + s*.10f, cy - s*.24f, p);
                    c.drawLine(x0, cy - s*.02f, cx + s*.02f, cy - s*.02f, p);
                    c.drawLine(x0, cy + s*.20f, cx - s*.06f, cy + s*.20f, p);
                    float ax = cx + s*.26f;
                    c.drawLine(ax, cy - s*.26f, ax, cy + s*.20f, p);
                    Path head = new Path();
                    head.moveTo(ax - s*.13f, cy + s*.08f); head.lineTo(ax + s*.13f, cy + s*.08f);
                    head.lineTo(ax, cy + s*.30f); head.close();
                    p.setStyle(Paint.Style.FILL); c.drawPath(head, p);
                    break;
                }
                case "share": {
                    p.setColor(Color.WHITE); p.setStrokeWidth(s*.07f);
                    float[][] pts = {{cx + s*.26f, cy - s*.28f}, {cx - s*.28f, cy}, {cx + s*.26f, cy + s*.28f}};
                    c.drawLine(pts[0][0], pts[0][1], pts[1][0], pts[1][1], p);
                    c.drawLine(pts[1][0], pts[1][1], pts[2][0], pts[2][1], p);
                    for (float[] pt : pts) c.drawCircle(pt[0], pt[1], s*.13f, p);
                    break;
                }
                case "sd": {
                    // tarjeta SD azul con contactos amarillos
                    p.setColor(0xFF2E9BE6);
                    Path card = new Path();
                    card.moveTo(cx - s*.30f, cy - s*.42f); card.lineTo(cx + s*.10f, cy - s*.42f);
                    card.lineTo(cx + s*.32f, cy - s*.20f); card.lineTo(cx + s*.32f, cy + s*.42f);
                    card.lineTo(cx - s*.30f, cy + s*.42f); card.close();
                    c.drawPath(card, p);
                    p.setColor(0xFFFFD23E);
                    for (int i = 0; i < 4; i++)
                        c.drawRect(cx - s*.22f + i*s*.13f, cy - s*.36f, cx - s*.14f + i*s*.13f, cy - s*.12f, p);
                    break;
                }
                case "halfcircle": {
                    // v21: círculo del almacenamiento interno con el
                    // porcentaje usado del dispositivo: anillo turquesa
                    // proporcional a lo usado + texto «NN%» al centro.
                    int pct = internalUsedPct;
                    RectF ring = new RectF(cx - s*.44f, cy - s*.44f, cx + s*.44f, cy + s*.44f);
                    p.setColor(Color.WHITE);
                    c.drawCircle(cx, cy, s*.44f, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(s*.13f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setColor(0xFFD7DEE3); // pista: lo libre
                    c.drawArc(ring, 0, 360, false, p);
                    if (pct > 0) {
                        p.setColor(TURQ); // arco: lo usado
                        c.drawArc(ring, -90, pct * 3.6f, false, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    String label = pct >= 0 ? pct + "%" : "—";
                    p.setColor(SLATE);
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(s * (label.length() > 3 ? .26f : .32f));
                    Paint.FontMetrics fm = p.getFontMetrics();
                    c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, p);
                    break;
                }
            }
            if (corner) {
                p.setColor(0xFFC9CDD2); p.setStyle(Paint.Style.FILL);
                Path tri = new Path();
                tri.moveTo(w - dp(13), h - dp(3)); tri.lineTo(w - dp(3), h - dp(3)); tri.lineTo(w - dp(3), h - dp(13));
                tri.close(); c.drawPath(tri, p);
            }
        }
    }

    class CheckBoxView extends View {
        boolean checked;
        CheckBoxView(boolean checked) { super(MainActivity.this); this.checked = checked; }
        void setChecked(boolean v) { checked = v; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float m = dp(2);
            p.setColor(Color.WHITE);
            c.drawRect(m, m, getWidth() - m, getHeight() - m, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1)); p.setColor(0xFF9AA0A6);
            c.drawRect(m, m, getWidth() - m, getHeight() - m, p);
            if (checked) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(3)); p.setColor(TURQ_D);
                p.setStrokeCap(Paint.Cap.ROUND);
                Path tick = new Path();
                tick.moveTo(getWidth()*.22f, getHeight()*.55f);
                tick.lineTo(getWidth()*.42f, getHeight()*.75f);
                tick.lineTo(getWidth()*.80f, getHeight()*.25f);
                c.drawPath(tick, p);
            }
        }
    }

    // ---------- interfaz ----------
    private TextView text(String s, int sp, int color, boolean boldItalic) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (boldItalic) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC));
        return t;
    }

    /** v21: título externo en Branda, relleno rojo con contorno azul
     *  claro delgado (trazo + relleno, como el título del reproductor). */
    class OutlineTextView extends TextView {
        int outlineColor = TITLE_OUTLINE;
        float outlineRatio = 0.05f;
        OutlineTextView() { super(MainActivity.this); setLayerType(LAYER_TYPE_SOFTWARE, null); } // v30: trazo real, no acelerado
        @Override protected void onDraw(Canvas c) {
            int fill = getCurrentTextColor();
            Paint paint = getPaint();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(1f, getTextSize() * outlineRatio));
            paint.setColor(outlineColor);
            super.onDraw(c);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            super.onDraw(c);
        }
    }

    private TextView videoTitle(String s, int sp) {
        OutlineTextView t = new OutlineTextView();
        t.setText(s); t.setTextSize(sp); t.setTextColor(TITLE_RED);
        t.setTypeface(branda);
        t.setPadding(dp(2), 0, dp(2), 0); // que el contorno no se recorte
        return t;
    }

    /** v49: opción de menú en Vampire Wars, rojo oscuro sin
     *  contorno, sobre verde/azul rey/rosa. */
    private TextView menuText(String txt, int sp) {
        OutlineTextView t = new OutlineTextView();
        t.outlineColor = Videos.MENU_OUTLINE_RED;
        t.outlineRatio = 0f; // v33 rojo oscuro sin contorno
        t.setText(txt); t.setTextSize(sp);
        t.setTextColor(Videos.MENU_TEXT_TURQ);
        t.setTypeface(gothik);
        t.setPadding(dp(2), 0, dp(2), 0);
        return t;
    }

    /** v18: efecto de presionar/sumir el botón (0.92 + oscurecer al
     *  tocar, regresa al soltar). No roba el click. */
    private void pressEffect(View v) {
        if (v == null) return;
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().cancel();
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start();
                    view.setAlpha(0.75f);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    view.setAlpha(1f);
                    break;
            }
            return false;
        });
    }

    private void buildUi() {
        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(SLATE); // v17: tras la barra de estado se ve pizarra
        // v17: bajar toda la interfaz bajo el inset de la barra de estado
        // (antes la barra pizarra quedaba tapada por el color del navbar)
        // y apoyar el fondo sobre el inset de navegación.
        rootFrame.setOnApplyWindowInsetsListener((v, in) -> {
            int top = in.getSystemWindowInsetTop();
            int bottom = in.getSystemWindowInsetBottom();
            rootFrame.setPadding(0, top, 0, bottom);
            return in;
        });
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(APP_BG); // v27 amarillo muy claro en todo
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        buildTopBar();
        body = new FrameLayout(this);
        body.setBackgroundColor(APP_BG);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        buildBottomBar();
        emptyView = text("No hay vídeos", 18, TURQ_D, true);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setBackgroundColor(APP_BG);
        toastView = new TextView(this);
        toastView.setTypeface(olde); toastView.setTextSize(20); toastView.setTextColor(Color.WHITE);
        toastView.setBackgroundColor(0xFF333333);
        toastView.setPadding(dp(22), dp(12), dp(22), dp(12));
        toastView.setVisibility(View.GONE);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2);
        tp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        tp.bottomMargin = dp(96);
        rootFrame.addView(toastView, tp);
        setContentView(rootFrame);
    }

    private void buildTopBar() {
        if (topBar != null) root.removeView(topBar);
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(SLATE);
        topBar.setPadding(dp(6), dp(4), dp(2), dp(4)); // v17 más baja/chica
        if (selecting) {
            selectAllBox = new CheckBoxView(!shown.isEmpty() && selected.size() == shown.size());
            selectAllBox.setOnClickListener(v -> toggleSelectAll());
            pressEffect(selectAllBox); // v18 sumir
            LinearLayout.LayoutParams cb = new LinearLayout.LayoutParams(dp(28), dp(28));
            cb.leftMargin = dp(6); cb.rightMargin = dp(10);
            topBar.addView(selectAllBox, cb);
            TextView t = text("Selec. todo", 19, Color.WHITE, true);
            t.setOnClickListener(v -> toggleSelectAll());
            pressEffect(t); // v18 sumir
            topBar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            countView = new TextView(this);
            countView.setTypeface(olde); countView.setTextSize(15); countView.setTextColor(Color.WHITE);
            countView.setPadding(0, 0, dp(12), 0);
            topBar.addView(countView);
            updateSelectionUi();
        } else {
            IconView clapper = new IconView("clapper", false);
            topBar.addView(clapper, new LinearLayout.LayoutParams(dp(36), dp(36))); // v17 iconos chicos
            // caja desplegable «Videos» con triangulito en la esquina
            FrameLayout spinner = new FrameLayout(this);
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFF565E68, 0xFF3E454E});
            bg.setStroke(dp(1), 0xFF22262C); bg.setCornerRadius(dp(3));
            spinner.setBackground(bg);
            spinnerLabel = new TextView(this);
            spinnerLabel.setTypeface(olde); spinnerLabel.setTextSize(18);
            spinnerLabel.setTextColor(Color.WHITE);
            spinnerLabel.setGravity(Gravity.CENTER_VERTICAL);
            spinnerLabel.setPadding(dp(16), 0, dp(8), 0);
            spinnerLabel.setSingleLine(true);
            spinner.addView(spinnerLabel, new FrameLayout.LayoutParams(-1, -1));
            IconView tri = new IconView("none", true);
            FrameLayout.LayoutParams trip = new FrameLayout.LayoutParams(dp(18), dp(18));
            trip.gravity = Gravity.BOTTOM | Gravity.END;
            spinner.addView(tri, trip);
            spinner.setOnClickListener(v -> showScopeMenu(spinner));
            pressEffect(spinner); // v18 sumir
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            sp.leftMargin = dp(8); sp.rightMargin = dp(10);
            topBar.addView(spinner, sp);
            updateSpinnerLabel();

            IconView viewIcon = new IconView("grid", true);
            viewIcon.setContentDescription("Vista");
            viewIcon.setOnClickListener(v -> showViewMenu(viewIcon));
            pressEffect(viewIcon); // v18 sumir
            topBar.addView(viewIcon, new LinearLayout.LayoutParams(dp(42), dp(40)));
            IconView sortIcon = new IconView("sort", true);
            sortIcon.setContentDescription("Ordenar");
            sortIcon.setOnClickListener(v -> showSortMenu(sortIcon));
            pressEffect(sortIcon); // v18 sumir
            topBar.addView(sortIcon, new LinearLayout.LayoutParams(dp(42), dp(40)));
            IconView shareIcon = new IconView("share", false);
            shareIcon.setContentDescription("Compartir");
            shareIcon.setOnClickListener(v -> enterSelection());
            pressEffect(shareIcon); // v18 sumir
            topBar.addView(shareIcon, new LinearLayout.LayoutParams(dp(42), dp(40)));
        }
        root.addView(topBar, 0);
    }

    private void updateSpinnerLabel() {
        if (spinnerLabel == null) return;
        spinnerLabel.setText(openFolder != null ? folderNameOf(openFolder)
                : scope == 3 ? "Favoritos" : scope == 2 ? "Recientes" : scope == 1 ? "Carpetas" : "Videos");
    }

    private static String folderNameOf(String key) {
        int i = key == null ? -1 : key.indexOf('|');
        return i >= 0 ? key.substring(i + 1) : key;
    }

    private void buildBottomBar() {
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(APP_BG); // v27 fondo general también en selección
        bottomBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bottomBar.setVisibility(View.GONE);
        TextView cancel = bottomButton("Cancelar", true);
        cancel.setOnClickListener(v -> exitSelection());
        pressEffect(cancel); // v18 sumir
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(58), 1f);
        lp1.rightMargin = dp(6);
        bottomBar.addView(cancel, lp1);
        shareBtn = bottomButton("Compartir", false);
        shareBtn.setOnClickListener(v -> { if (!selected.isEmpty()) shareSelected(); });
        pressEffect(shareBtn); // v18 sumir
        bottomBar.addView(shareBtn, new LinearLayout.LayoutParams(0, dp(58), 1f));
        root.addView(bottomBar);
    }

    private TextView bottomButton(String s, boolean enabled) {
        TextView t = text(s, 22, enabled ? Color.BLACK : 0xFFB9BFC6, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                enabled ? new int[]{Color.WHITE, 0xFFDDE2E7}
                        : new int[]{0xFFC9CFD6, 0xFFB7BEC7});
        bg.setStroke(dp(1), 0xFF7E8791); bg.setCornerRadius(dp(2));
        t.setBackground(bg);
        return t;
    }

    // ---------- menús blancos Olde English ----------
    private void showPopup(View anchor, String[] items, int checkedIdx,
                           java.util.function.IntConsumer onPick) {
        showPopup(anchor, items, checkedIdx, onPick, false);
    }
    // v51: solo vista/orden en Olde English; demás menús Vampire Wars
    private void showPopup(View anchor, String[] items, int checkedIdx,
                           java.util.function.IntConsumer onPick, boolean oldeFont) {
        // v27: cada menú que se abre cambia el fondo en ciclo
        // verde -> azul rey -> rosa
        int menuBg = Videos.nextMenuColor();
        int menuText = Videos.menuTextColor(menuBg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(menuBg);
        box.setElevation(dp(8));
        PopupWindow pop = new PopupWindow(box, dp(330), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pop.setBackgroundDrawable(new GradientDrawable());
        pop.setOutsideTouchable(true);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(28), 0, dp(20), 0);
            TextView t = menuText(items[i], 31); // v28 más grande
            if (oldeFont) t.setTypeface(olde);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (i == checkedIdx) {
                TextView check = menuText("✓", 30);
                row.addView(check);
            }
            row.setOnClickListener(v -> { pop.dismiss(); onPick.accept(idx); });
            pressEffect(row); // v18
            box.addView(row, new LinearLayout.LayoutParams(-1, dp(74)));
            if (i < items.length - 1) {
                View div = new View(this);
                div.setBackgroundColor(Videos.shade(menuBg, 0.75f));
                box.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
            }
        }
        int xoff = anchor.getWidth() - dp(330);
        pop.showAsDropDown(anchor, xoff, dp(4));
        box.setAlpha(0f); box.setTranslationY(-dp(14));
        box.animate().alpha(1f).translationY(0).setDuration(180).start();
    }

    private void showScopeMenu(View anchor) {
        // v27: Ocultar álbumes + Mostrar álbumes ocultos, como la Galería
        String[] items = {"Videos", "Carpetas", "Recientes", "Favoritos", "Ocultar álbumes",
                showHidden ? "Ocultar álbumes ocultos" : "Mostrar álbumes ocultos"};
        showPopup(anchor, items, scope, idx -> {
            if (idx == 4) { hideAlbumsDialog(); return; }
            if (idx == 5) {
                if (hiddenFolders.isEmpty() && !showHidden) {
                    toast("No hay álbumes ocultos.");
                    return;
                }
                showHidden = !showHidden;
                prefs().edit().putBoolean("showHidden", showHidden).apply();
                if (!showHidden && openFolder != null
                        && hiddenFolders.contains(openFolder)) openFolder = null;
                animateBody = true; buildTopBar(); render();
                return;
            }
            scope = idx; openFolder = null;
            if (idx == 1) viewMode = 2;
            else if (viewMode == 2) viewMode = 1;
            prefs().edit().putInt("viewMode", viewMode).apply();
            animateBody = true; buildTopBar(); render();
        }, true); // v53: este recuadro también en Olde English
    }

    /** v27: ¿este vídeo pertenece a un álbum oculto (y no se muestran)? */
    private boolean isHiddenItem(Videos.Item it) {
        return !showHidden && hiddenFolders.contains(it.folderKey());
    }

    private void saveHidden() {
        prefs().edit()
                .putStringSet("hiddenFolders", new HashSet<>(hiddenFolders))
                .putBoolean("showHidden", showHidden).apply();
    }

    /** v27: seleccionar álbumes/carpetas para ocultar (persistente). */
    private void hideAlbumsDialog() {
        Map<String, FolderInfo> map = new LinkedHashMap<>();
        for (Videos.Item it : all) {
            FolderInfo f = map.computeIfAbsent(it.folderKey(), k -> {
                FolderInfo fi = new FolderInfo();
                fi.name = it.folder; fi.volume = it.volume;
                fi.removable = it.removable; fi.relPath = it.path;
                return fi;
            });
            f.add(it); // v35
        }
        List<FolderInfo> folders = new ArrayList<>(map.values());
        applyFolderSort(folders); // v35
        if (folders.isEmpty()) { toast("No hay álbumes."); return; }
        Set<String> temp = new HashSet<>(hiddenFolders);
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(bg);
        TextView head = menuText("Ocultar álbumes", 33);
        head.setTypeface(olde); // v49: título como ya se veía
        head.setBackgroundColor(Videos.shade(bg, 0.78f));
        head.setPadding(dp(22), dp(14), dp(22), dp(14));
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setBackgroundColor(bg);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setBackgroundColor(bg);
        scroll.addView(rows);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        for (FolderInfo f : folders) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(10), dp(18), dp(10));
            CheckBoxView cb = new CheckBoxView(temp.contains(f.key()));
            row.addView(cb, new LinearLayout.LayoutParams(dp(32), dp(32)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(14), 0, 0, 0);
            TextView name = menuText(f.name, 29);
            col.addView(name);
            TextView sub = menuText("", 19);
            sub.setText(f.count + " video(s) · "
                    + (f.removable ? "Tarjeta SD" : "Almacenamiento interno"));
            col.addView(sub);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> {
                if (temp.contains(f.key())) temp.remove(f.key());
                else temp.add(f.key());
                cb.setChecked(temp.contains(f.key()));
            });
            pressEffect(row);
            rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
            View div = new View(this);
            div.setBackgroundColor(Videos.shade(bg, 0.78f));
            rows.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        }
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setBackgroundColor(Videos.shade(bg, 0.78f));
        TextView cancel = menuText("Cancelar", 29);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(14), 0, dp(14));
        TextView save = menuText("Guardar", 29);
        save.setGravity(Gravity.CENTER);
        save.setPadding(0, dp(14), 0, dp(14));
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1f));
        buttons.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog d = new AlertDialog.Builder(this).setView(box).create();
        cancel.setOnClickListener(v -> d.dismiss());
        pressEffect(cancel); pressEffect(save);
        save.setOnClickListener(v -> {
            hiddenFolders.clear();
            hiddenFolders.addAll(temp);
            if (!showHidden && openFolder != null
                    && hiddenFolders.contains(openFolder)) openFolder = null;
            saveHidden();
            d.dismiss();
            animateBody = true; buildTopBar(); render();
            toast(hiddenFolders.isEmpty() ? "Sin álbumes ocultos."
                    : hiddenFolders.size() + " álbum(es) oculto(s).");
        });
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(bg));
            int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            d.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.92f), h);
        }
    }

    /** v27: diálogo con fondo en ciclo verde/azul rey/rosa. */
    private void showColored(AlertDialog d) {
        int bg = Videos.nextMenuColor();
        int fg = Videos.menuTextColor(bg);
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(bg));
            View decor = d.getWindow().getDecorView();
            recolorTree(decor, bg, fg);
            // v49: las filas de setItems (Abrir/Ocultar álbum/Eliminar
            // carpeta, Reproducir/Compartir/...) las crea el ListView
            // DESPUÉS de show(), por eso quedaban en la fuente por
            // defecto de la foto de Tadeo. Recolorear otra vez tras el
            // layout, cuando las filas ya existen.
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

    private void recolorTree(View v, int bg, int fg) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(Videos.MENU_TEXT_TURQ); // v33 rojo oscuro
            // v49: título del diálogo como ya se veía (Olde English);
            // opciones y demás textos en Vampire Wars.
            tv.setTypeface(tv.getId() == android.R.id.title ? olde : gothik);
            if (tv instanceof OutlineTextView) {
                ((OutlineTextView) tv).outlineRatio = 0f; // v33 sin contorno
            } else {
                tv.setShadowLayer(0, 0, 0, 0); // v33 sin contorno/sombra
                // v49: agrandar una sola vez aunque se recoloree de
                // nuevo tras el layout (filas de setItems).
                if (tv.getTag() == null) {
                    tv.setTag("recolored");
                    float px = tv.getTextSize();
                    if (px > 0) tv.setTextSize(
                            android.util.TypedValue.COMPLEX_UNIT_PX, px * 1.22f);
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            // fondos de contenedores del diálogo al color del ciclo
            if (g instanceof LinearLayout || g instanceof android.widget.ScrollView
                    || g instanceof ListView)
                g.setBackgroundColor(bg);
            for (int i = 0; i < g.getChildCount(); i++)
                recolorTree(g.getChildAt(i), bg, fg);
        }
    }

    private void showViewMenu(View anchor) {
        // v52: Favoritos EN ESTE recuadro verde (Cuadrícula/Lista/
        // Carpeta/Favoritos), como pidió Tadeo con la flecha.
        int checked = scope == 3 ? 3 : viewMode;
        showPopup(anchor, new String[]{"Cuadrícula", "Lista", "Carpeta", "Favoritos"}, checked, idx -> {
            if (idx == 3) {
                scope = 3; openFolder = null; viewMode = 2; // álbumes favoritos; tocar uno muestra sus vídeos
            } else {
                viewMode = idx;
                if (idx == 2) { scope = 1; openFolder = null; }
                else if (scope == 1 || scope == 3) { scope = 0; openFolder = null; }
            }
            prefs().edit().putInt("viewMode", viewMode).apply();
            animateBody = true; buildTopBar(); render();
        }, true);
    }

    private void showSortMenu(View anchor) {
        showPopup(anchor, new String[]{"Título", "Fecha", "Tamaño", "Tipo"}, sort, idx -> {
            sort = idx;
            prefs().edit().putInt("sort14", sort).apply();
            animateBody = true; render();
        }, true);
    }

    // ---------- selección para compartir ----------
    private void enterSelection() {
        selecting = true; selected.clear();
        buildTopBar(); render();
        bottomBar.setVisibility(View.VISIBLE);
        bottomBar.setTranslationY(dp(70));
        bottomBar.animate().translationY(0).setDuration(220).start();
        updateSelectionUi();
    }

    private void exitSelection() {
        selecting = false; selected.clear();
        bottomBar.animate().translationY(dp(70)).setDuration(180)
                .withEndAction(() -> bottomBar.setVisibility(View.GONE)).start();
        buildTopBar(); render();
    }

    private void toggleSelectAll() {
        if (selected.size() == shown.size()) selected.clear();
        else for (Videos.Item it : shown) selected.add(it.id);
        updateSelectionUi(); render();
    }

    private void updateSelectionUi() {
        if (countView != null) countView.setText(selected.size() + " seleccionado(s)");
        if (selectAllBox != null)
            selectAllBox.setChecked(!shown.isEmpty() && selected.size() == shown.size());
        if (shareBtn != null) {
            boolean en = !selected.isEmpty();
            TextView fresh = bottomButton("Compartir", en);
            shareBtn.setTextColor(fresh.getCurrentTextColor());
            shareBtn.setBackground(fresh.getBackground());
        }
    }

    private void shareSelected() {
        ArrayList<Uri> uris = new ArrayList<>();
        for (Videos.Item it : shown) if (selected.contains(it.id)) uris.add(it.uri());
        if (uris.isEmpty()) return;
        Intent in;
        if (uris.size() == 1) {
            in = new Intent(Intent.ACTION_SEND);
            in.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            in = new Intent(Intent.ACTION_SEND_MULTIPLE);
            in.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        in.setType("video/*");
        in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(in, "Compartir")); }
        catch (Exception e) { toast("No se pudo compartir."); }
    }

    private void toast(String msg) {
        toastView.setText(msg);
        toastView.setVisibility(View.VISIBLE);
        toastView.setAlpha(0f);
        toastView.animate().alpha(1f).setDuration(200).start();
        ui.removeCallbacksAndMessages("toast");
        ui.postDelayed(() -> toastView.animate().alpha(0f).setDuration(300)
                .withEndAction(() -> toastView.setVisibility(View.GONE)).start(), 2200);
    }

    // ---------- datos ----------
    private void reload() {
        io.execute(() -> {
            List<Videos.Item> items = Videos.load(this);
            ui.post(() -> { all = items; render(); });
        });
    }

    private void applySort(List<Videos.Item> list) {
        switch (sort) {
            case 1: list.sort((a, b) -> Long.compare(b.modified, a.modified)); break;
            case 2: list.sort((a, b) -> Long.compare(b.size, a.size)); break;
            case 3: list.sort((a, b) -> {
                int c = a.mime.compareToIgnoreCase(b.mime);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }); break;
            default: list.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        }
    }

    private static String sectionOf(String title) {
        if (title == null || title.isEmpty()) return "#";
        char ch = Character.toUpperCase(title.charAt(0));
        return Character.isLetter(ch) ? String.valueOf(ch) : "#";
    }

    private static class FolderInfo {
        String name; int count; Videos.Item cover;
        boolean removable; String volume = "", relPath = "";
        long newest = 0, totalSize = 0; // v35 orden de carpetas
        final List<Videos.Item> items = new ArrayList<>();
        String key() { return volume + "|" + name; }
        void add(Videos.Item it) {
            count++; items.add(it);
            if (cover == null) cover = it;
            newest = Math.max(newest, it.modified);
            totalSize += Math.max(0, it.size);
        }
        String dominantType() {
            Map<String, Integer> counts = new HashMap<>();
            String best = ""; int bestN = -1;
            for (Videos.Item it : items) {
                String t = it.mime == null ? "" : it.mime;
                int n = counts.getOrDefault(t, 0) + 1;
                counts.put(t, n);
                if (n > bestN) { bestN = n; best = t; }
            }
            return best;
        }
    }

    // v35: las carpetas se ordenan con la misma opción que los vídeos:
    // Fecha = vídeo más nuevo, Tamaño = total, Tipo = tipo dominante.
    private void applyFolderSort(List<FolderInfo> folders) {
        switch (sort) {
            case 1: folders.sort((a, b) -> {
                int c = Long.compare(b.newest, a.newest);
                return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
            }); break;
            case 2: folders.sort((a, b) -> {
                int c = Long.compare(b.totalSize, a.totalSize);
                return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
            }); break;
            case 3: folders.sort((a, b) -> {
                int c = a.dominantType().compareToIgnoreCase(b.dominantType());
                return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
            }); break;
            default: folders.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        }
    }

    private void render() {
        body.removeAllViews();
        updateSpinnerLabel();
        boolean cubeIn = animateBody;
        if (animateBody) {
            // v16: transición tipo cubo al entrar/regresar de pantalla
            body.animate().cancel();
            body.setCameraDistance(dp(1400));
            // v17: avanzar gira desde la izquierda; regresar/retroceder
            // gira al revés, desde la derecha (cubo invertido)
            body.setPivotX(cubeReverse ? Math.max(1, body.getWidth()) : 0);
            body.setPivotY(Math.max(1, body.getHeight()) / 2f);
            body.setRotationY(cubeReverse ? 38f : -38f);
            cubeReverse = false;
            body.setAlpha(0.3f);
            body.animate().rotationY(0f).alpha(1f).setDuration(360)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            animateBody = false;
        }
        // vista Carpeta (sin carpeta abierta)
        if (viewMode == 2 && openFolder == null && !selecting) {
            Map<String, FolderInfo> map = new LinkedHashMap<>();
            Set<String> favSet = scope == 3 ? Videos.favorites(this) : null;
            for (Videos.Item it : all) {
                if (isHiddenItem(it)) continue; // v27 álbum oculto
                if (favSet != null && !favSet.contains(
                        Videos.canonicalFav(it.uri().toString()))) continue;
                // v15: misma carpeta en interno y en SD son álbumes distintos
                FolderInfo f = map.computeIfAbsent(it.folderKey(), k -> {
                    FolderInfo fi = new FolderInfo();
                    fi.name = it.folder; fi.volume = it.volume;
                    fi.removable = it.removable; fi.relPath = it.path;
                    return fi;
                });
                f.add(it); // v35
            }
            List<FolderInfo> folders = new ArrayList<>(map.values());
            applyFolderSort(folders); // v35
            if (folders.isEmpty()) { showEmpty(scope == 3 ? "Aún no tienes favoritos.\nMarca un vídeo con ★ en el reproductor." : "No hay carpetas con vídeos"); return; }
            ListView lv = new ListView(this);
            lv.setDividerHeight(dp(1));
            lv.setBackgroundColor(APP_BG);
            lv.setAdapter(new BaseAdapter() {
                public int getCount() { return folders.size(); }
                public Object getItem(int i) { return folders.get(i); }
                public long getItemId(int i) { return i; }
                public View getView(int i, View cv, ViewGroup parent) {
                    FolderInfo f = folders.get(i);
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setBackgroundColor(APP_BG);
                    row.setPadding(dp(10), dp(8), dp(14), dp(8));
                    ImageView thumb = thumbView(dp(76), dp(56));
                    loadThumb(thumb, f.cover);
                    row.addView(thumb);
                    LinearLayout col = new LinearLayout(MainActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setPadding(dp(14), 0, 0, 0);
                    col.addView(videoTitle(f.name, 21)); // v21 Branda rojo/azul claro
                    col.addView(text(f.count + " video(s) · "
                            + (f.removable ? "Tarjeta SD" : "Almacenamiento interno")
                            + (hiddenFolders.contains(f.key()) ? " · Oculto" : ""),
                            14, 0xFF888888, false));
                    row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                    // v15: interno = solo círculo; SD = solo tarjeta SD
                    if (f.removable)
                        row.addView(new IconView("sd", false),
                                new LinearLayout.LayoutParams(dp(26), dp(34)));
                    else
                        row.addView(new IconView("halfcircle", false), // v21 círculo con % usado
                                new LinearLayout.LayoutParams(dp(38), dp(38)));
                    return row;
                }
            });
            lv.setOnItemClickListener((p, v, i, id) -> {
                openFolder = folders.get(i).key();
                viewMode = 1; animateBody = true;
                buildTopBar(); render();
            });
            lv.setOnItemLongClickListener((p, v, i, id) -> {
                folderMenu(folders.get(i));
                return true;
            });
            body.addView(lv, new FrameLayout.LayoutParams(-1, -1));
            if (cubeIn) cascadeIn(lv);
            return;
        }

        shown = new ArrayList<>();
        if (scope == 2 && openFolder == null) {
            String rec = prefs().getString("recents", "");
            if (!rec.isEmpty()) for (String s : rec.split(",")) {
                try {
                    long id = Long.parseLong(s);
                    for (Videos.Item it : all)
                        if (it.id == id && !isHiddenItem(it)) { shown.add(it); break; }
                } catch (NumberFormatException ignored) {}
            }
            if (sort != 1) applySort(shown);
        } else {
            Set<String> favSet = scope == 3 ? Videos.favorites(this) : null;
            for (Videos.Item it : all)
                if (!isHiddenItem(it)
                        && (favSet == null || favSet.contains(
                            Videos.canonicalFav(it.uri().toString())))
                        && (openFolder == null || openFolder.equals(it.folderKey())))
                    shown.add(it);
            applySort(shown);
        }
        if (shown.isEmpty()) {
            showEmpty(scope == 3 ? "Aún no tienes favoritos.\nMarca un vídeo con ★ en el reproductor." : scope == 2 ? "Aún no reproduces ningún vídeo" : "No hay vídeos");
            updateSelectionUi();
            return;
        }
        cascadeNext = cubeIn;
        if (viewMode == 0) renderGrid(); else renderList();
        updateSelectionUi();
    }

    private void renderList() {
        // filas con encabezados de sección (#, A, B…) al ordenar por título
        List<Object> rows = new ArrayList<>();
        String lastSection = null;
        for (Videos.Item it : shown) {
            if (sort == 0) {
                String sec = sectionOf(it.title);
                if (!sec.equals(lastSection)) { rows.add(sec); lastSection = sec; }
            }
            rows.add(it);
        }
        ListView lv = new ListView(this);
        lv.setDividerHeight(dp(1));
        lv.setBackgroundColor(APP_BG);
        lv.setAdapter(new BaseAdapter() {
            public int getCount() { return rows.size(); }
            public Object getItem(int i) { return rows.get(i); }
            public long getItemId(int i) {
                Object o = rows.get(i);
                return o instanceof Videos.Item ? ((Videos.Item) o).id : -i - 1;
            }
            public boolean isEnabled(int i) { return rows.get(i) instanceof Videos.Item; }
            public View getView(int i, View cv, ViewGroup parent) {
                Object o = rows.get(i);
                if (o instanceof String) {
                    LinearLayout head = new LinearLayout(MainActivity.this);
                    head.setOrientation(LinearLayout.VERTICAL);
                    head.setBackgroundColor(APP_BG);
                    TextView t = text((String) o, 19, TURQ, true);
                    t.setPadding(dp(14), dp(6), 0, dp(4));
                    head.addView(t);
                    View line = new View(MainActivity.this);
                    line.setBackgroundColor(TURQ);
                    head.addView(line, new LinearLayout.LayoutParams(-1, dp(2)));
                    return head;
                }
                Videos.Item it = (Videos.Item) o;
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundColor(APP_BG);
                FrameLayout tw = new FrameLayout(MainActivity.this);
                ImageView thumb = thumbView(dp(138), dp(92));
                loadThumb(thumb, it);
                tw.addView(thumb);
                if (selecting) {
                    CheckBoxView cb = new CheckBoxView(selected.contains(it.id));
                    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(dp(32), dp(32));
                    cp.leftMargin = dp(8); cp.topMargin = dp(8);
                    tw.addView(cb, cp);
                }
                row.addView(tw);
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(16), 0, dp(8), 0);
                TextView title = videoTitle(it.title, 24); // v21 Branda rojo/azul claro
                title.setMaxLines(2);
                col.addView(title);
                col.addView(text(Videos.fmtTime(it.duration), 15, TURQ, false));
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                // v15: un solo símbolo según almacenamiento real del vídeo
                LinearLayout icons = new LinearLayout(MainActivity.this);
                icons.setOrientation(LinearLayout.VERTICAL);
                icons.setGravity(Gravity.CENTER_HORIZONTAL);
                icons.setPadding(0, 0, dp(14), 0);
                if (it.removable)
                    icons.addView(new IconView("sd", false),
                            new LinearLayout.LayoutParams(dp(24), dp(32)));
                else
                    icons.addView(new IconView("halfcircle", false), // v21 círculo con % usado
                            new LinearLayout.LayoutParams(dp(38), dp(38)));
                row.addView(icons);
                return row;
            }
        });
        lv.setOnItemClickListener((p, v, i, id) -> {
            Object o = rows.get(i);
            if (o instanceof Videos.Item) onItemTap((Videos.Item) o);
        });
        lv.setOnItemLongClickListener((p, v, i, id) -> {
            Object o = rows.get(i);
            if (o instanceof Videos.Item && !selecting) { itemMenu((Videos.Item) o); return true; }
            return false;
        });
        body.addView(lv, new FrameLayout.LayoutParams(-1, -1));
        if (cascadeNext) { cascadeNext = false; cascadeIn(lv); }
    }

    /** v16: cascada — las filas/mosaicos visibles entran escalonados. */
    private void cascadeIn(final android.widget.AbsListView list) {
        list.post(() -> {
            int n = Math.min(list.getChildCount(), 14);
            for (int i = 0; i < n; i++) {
                View child = list.getChildAt(i);
                if (child == null) continue;
                child.animate().cancel();
                child.setAlpha(0f);
                child.setTranslationY(dp(36));
                child.setRotationX(-18f);
                child.setCameraDistance(dp(1200));
                child.animate().alpha(1f).translationY(0f).rotationX(0f)
                        .setStartDelay(i * 45L).setDuration(300)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            }
        });
    }

    private void renderGrid() {
        GridView gv = new GridView(this);
        boolean landscape = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        gv.setNumColumns(landscape ? 4 : 2);
        gv.setHorizontalSpacing(dp(3));
        gv.setVerticalSpacing(dp(3));
        gv.setPadding(dp(3), dp(3), dp(3), dp(3));
        gv.setBackgroundColor(APP_BG);
        gv.setAdapter(new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).id; }
            public View getView(int i, View cv, ViewGroup parent) {
                Videos.Item it = shown.get(i);
                FrameLayout cell = new FrameLayout(MainActivity.this);
                int cols = landscape ? 4 : 2;
                int w = parent.getWidth() > 0 ? parent.getWidth() / cols : dp(170);
                cell.setLayoutParams(new GridView.LayoutParams(w, (int) (w * 0.78f)));
                ImageView thumb = new ImageView(MainActivity.this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setBackgroundColor(0xFF333333);
                loadThumb(thumb, it);
                cell.addView(thumb, new FrameLayout.LayoutParams(-1, -1));
                // iconos chicos arriba a la derecha
                LinearLayout icons = new LinearLayout(MainActivity.this);
                icons.setOrientation(LinearLayout.HORIZONTAL);
                if (it.removable)
                    icons.addView(new IconView("sd", false),
                            new LinearLayout.LayoutParams(dp(18), dp(24)));
                else
                    icons.addView(new IconView("halfcircle", false), // v21 círculo con % usado
                            new LinearLayout.LayoutParams(dp(32), dp(32)));
                FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(-2, -2);
                ip.gravity = Gravity.TOP | Gravity.END;
                ip.topMargin = dp(6); ip.rightMargin = dp(6);
                cell.addView(icons, ip);
                if (selecting) {
                    CheckBoxView cb = new CheckBoxView(selected.contains(it.id));
                    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(dp(32), dp(32));
                    cp.leftMargin = dp(8); cp.topMargin = dp(8);
                    cell.addView(cb, cp);
                }
                // nombre + duración sobre degradado abajo
                LinearLayout overlay = new LinearLayout(MainActivity.this);
                overlay.setOrientation(LinearLayout.VERTICAL);
                overlay.setPadding(dp(10), dp(14), dp(10), dp(6));
                GradientDrawable grad = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x00000000, 0xB3000000});
                overlay.setBackground(grad);
                TextView name = videoTitle(it.title, 18); // v21 Branda rojo/azul claro
                name.setMaxLines(1);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                overlay.addView(name);
                overlay.addView(text(Videos.fmtTime(it.duration), 13, 0xFFBFEFF5, false));
                FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(-1, -2);
                op.gravity = Gravity.BOTTOM;
                cell.addView(overlay, op);
                return cell;
            }
        });
        gv.setOnItemClickListener((p, v, i, id) -> onItemTap(shown.get(i)));
        gv.setOnItemLongClickListener((p, v, i, id) -> {
            if (!selecting) { itemMenu(shown.get(i)); return true; }
            return false;
        });
        body.addView(gv, new FrameLayout.LayoutParams(-1, -1));
        if (cascadeNext) { cascadeNext = false; cascadeIn(gv); }
    }

    private void onItemTap(Videos.Item it) {
        if (selecting) {
            if (selected.contains(it.id)) selected.remove(it.id);
            else selected.add(it.id);
            updateSelectionUi(); render();
        } else {
            play(shown.indexOf(it));
        }
    }

    private void showEmpty(String msg) {
        emptyView.setText(msg);
        if (emptyView.getParent() != null)
            ((ViewGroup) emptyView.getParent()).removeView(emptyView);
        body.removeAllViews();
        body.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));
    }

    private ImageView thumbView(int w, int h) {
        ImageView iv = new ImageView(this);
        iv.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0xFF444444);
        return iv;
    }

    private void loadThumb(ImageView iv, Videos.Item it) {
        if (it == null) return;
        iv.setTag(it.id);
        io.execute(() -> {
            try {
                Bitmap bmp = getContentResolver().loadThumbnail(
                        it.uri(), new Size(360, 240), null);
                ui.post(() -> {
                    if (Long.valueOf(it.id).equals(iv.getTag())) iv.setImageBitmap(bmp);
                });
            } catch (Exception ignored) {}
        });
    }

    private void play(int index) {
        ArrayList<String> uris = new ArrayList<>();
        ArrayList<String> titles = new ArrayList<>();
        for (Videos.Item it : shown) {
            uris.add(it.uri().toString());
            titles.add(it.title);
        }
        PlayerActivity.playlistUris = uris;
        PlayerActivity.playlistTitles = titles;
        Intent in = new Intent(this, PlayerActivity.class);
        in.putExtra("index", index);
        if (index >= 0 && index < shown.size()) in.setData(shown.get(index).uri());
        in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { returningFromPlayer = true; startActivity(in); }
        catch (Exception e) { returningFromPlayer = false; toast("No se pudo abrir el reproductor."); }
    }

    private void itemMenu(Videos.Item it) {
        showColored(new AlertDialog.Builder(this)
                .setTitle(it.title)
                .setItems(new String[]{"Reproducir", "Compartir", "Detalles", "Eliminar"},
                        (d, which) -> {
                            if (which == 0) play(shown.indexOf(it));
                            else if (which == 1) share(it);
                            else if (which == 2) details(it);
                            else delete(it);
                        })
                .create());
    }

    private void share(Videos.Item it) {
        Intent in = new Intent(Intent.ACTION_SEND);
        in.setType(it.mime.isEmpty() ? "video/*" : it.mime);
        in.putExtra(Intent.EXTRA_STREAM, it.uri());
        in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(in, "Compartir"));
    }

    private void details(Videos.Item it) {
        String date = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(new Date(it.modified * 1000));
        String msg = "Título: " + it.title
                + "\nDía y hora: " + date
                + "\nTipo: " + (it.mime.isEmpty() ? "video" : it.mime)
                + "\nDuración: " + Videos.fmtTime(it.duration)
                + "\nResolución: " + it.width + " x " + it.height
                + "\nTamaño: " + Videos.fmtSize(it.size)
                + codecLines(it)
                + "\nRuta: " + it.path + it.name;
        showColored(new AlertDialog.Builder(this)
                .setTitle("Detalles").setMessage(msg)
                .setPositiveButton("OK", null).create());
    }


    // v54: códecs/pistas en Detalles (diagnóstico audio iPhone).
    private String codecLines(Videos.Item it) {
        StringBuilder sb = new StringBuilder();
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(this, it.uri(), null);
            int videos = 0, audios = 0;
            StringBuilder detail = new StringBuilder();
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.containsKey(MediaFormat.KEY_MIME)
                        ? String.valueOf(f.getString(MediaFormat.KEY_MIME)) : "";
                if (mime.startsWith("video/")) {
                    videos++;
                    detail.append("\nCódec de video: ").append(mime);
                } else if (mime.startsWith("audio/")) {
                    audios++;
                    detail.append("\nCódec de audio: ").append(mime);
                    try { if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                        detail.append(", ").append(f.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                                .append(" canal(es)"); } catch (Exception ignored) {}
                    try { if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                        detail.append(", ").append(f.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                                .append(" Hz"); } catch (Exception ignored) {}
                }
            }
            sb.append("\nPistas: ").append(ex.getTrackCount())
                    .append(" (video ").append(videos)
                    .append(", audio ").append(audios).append(")");
            sb.append(detail);
            if (audios == 0) sb.append("\nAudio: sin pista de audio en el archivo");
        } catch (Exception ignored) {
            sb.append("\nCódecs: no se pudieron leer");
        } finally { try { ex.release(); } catch (Exception ignored) {} }
        return sb.toString();
    }

    private void delete(Videos.Item it) {
        showColored(new AlertDialog.Builder(this)
                .setTitle("Eliminar permanentemente")
                .setMessage("¿Eliminar «" + it.title + "» permanentemente? No se podrá recuperar.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Eliminar", (d, w) ->
                        requestDelete(Collections.singletonList(it), 9))
                .create());
    }

    // v15: eliminar álbum/carpeta completa (presión larga en Carpeta)
    private void folderMenu(FolderInfo f) {
        boolean isHidden = hiddenFolders.contains(f.key());
        showColored(new AlertDialog.Builder(this)
                .setTitle(f.name)
                .setItems(new String[]{"Abrir",
                        isHidden ? "Mostrar álbum" : "Ocultar álbum",
                        "Eliminar carpeta"}, (d, which) -> {
                    if (which == 1) {
                        if (isHidden) hiddenFolders.remove(f.key());
                        else hiddenFolders.add(f.key());
                        saveHidden();
                        animateBody = true; render();
                        toast(isHidden ? "Álbum visible." : "Álbum oculto.");
                    } else if (which == 0) {
                        openFolder = f.key(); viewMode = 1; animateBody = true;
                        buildTopBar(); render();
                    } else {
                        showColored(new AlertDialog.Builder(this)
                                .setTitle("Eliminar carpeta")
                                .setMessage("¿Eliminar la carpeta «" + f.name + "» y sus "
                                        + f.count + " video(s) permanentemente? "
                                        + "No se podrán recuperar.")
                                .setNegativeButton("Cancelar", null)
                                .setPositiveButton("Eliminar", (d2, w2) -> {
                                    pendingFolder = f;
                                    requestDelete(new ArrayList<>(f.items), 10);
                                })
                                .create());
                    }
                })
                .create());
    }

    private FolderInfo pendingFolder;

    /** Borrado permanente con consentimiento de Android; nunca papelera,
     *  nunca cierre: cualquier error sale en diálogo en español. */
    private void requestDelete(List<Videos.Item> items, int requestCode) {
        try {
            List<Uri> uris = new ArrayList<>();
            for (Videos.Item it : items) if (it != null) uris.add(it.uri());
            if (uris.isEmpty()) { toast("No hay nada que eliminar."); return; }
            this.startIntentSenderForResult(android.provider.MediaStore.createDeleteRequest(this.getContentResolver(), uris).getIntentSender(), requestCode, null, 0, 0, 0);
        } catch (Throwable e) {
            pendingFolder = null;
            showColored(new AlertDialog.Builder(this)
                    .setTitle("No se pudo eliminar")
                    .setMessage("Android no permitió eliminar: "
                            + e.getClass().getSimpleName()
                            + (e.getMessage() != null ? " — " + e.getMessage() : ""))
                    .setPositiveButton("OK", null)
                    .create());
        }
    }

    /** Tras borrar los vídeos, intenta quitar la carpeta física si quedó vacía. */
    private void deleteEmptyFolder(FolderInfo f) {
        if (f == null) return;
        try {
            android.os.storage.StorageManager sm = (android.os.storage.StorageManager)
                    getSystemService(STORAGE_SERVICE);
            if (sm == null) return;
            for (android.os.storage.StorageVolume v : sm.getStorageVolumes()) {
                boolean match = f.removable
                        ? (v.getUuid() != null && v.getUuid().equalsIgnoreCase(f.volume))
                        : v.isPrimary();
                java.io.File root = v.getDirectory();
                if (!match || root == null) continue;
                java.io.File dir = new java.io.File(root, f.relPath);
                String[] left = dir.list();
                if (dir.isDirectory() && (left == null || left.length == 0)) dir.delete();
            }
        } catch (Exception ignored) {
            // Sin acceso directo la carpeta vacía puede quedar en el gestor;
            // en la lista ya no aparece porque no tiene vídeos.
        }
    }

    @Override protected void onActivityResult(int rc, int result, Intent data) {
        super.onActivityResult(rc, result, data);
        if (rc == 9 || rc == 10) {
            if (result == RESULT_OK) {
                if (rc == 10) { deleteEmptyFolder(pendingFolder); toast("Carpeta eliminada."); }
                else toast("Eliminado permanentemente.");
            } else {
                toast("Eliminación cancelada.");
            }
            pendingFolder = null;
            reload();
        }
    }

    @Override public void onBackPressed() { handleBack(); }

    /** Retroceso pantalla por pantalla: selección → carpeta → salir. */
    private void handleBack() {
        // v17: cubo invertido también al regresar de una página
        if (selecting) { animateBody = true; cubeReverse = true; exitSelection(); return; }
        if (openFolder != null) {
            openFolder = null; viewMode = 2; if (scope != 3) scope = 1; // v50 álbum favorito regresa a Favoritos
            animateBody = true; cubeReverse = true; buildTopBar(); render();
            return;
        }
        finish();
    }
}
