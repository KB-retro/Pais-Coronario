package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Editor táctil interactivo para recolocar, escalar, reasignar funciones y elegir
 *  estética (Crow Country / Xbox) en pantallas panorámicas (16:9 / 20:9) y cuadradas (4:3). */
public final class EditarTactilActivity extends Activity {

    private static final int SCALE_MIN = 75;
    private static final int SCALE_MAX = 130;
    private static final int SCALE_STEP = 5;

    static final class ActionSpec {
        final String key;
        final String name;
        final String shortLabel;
        final String iconName;
        final String xboxLabel;
        final int xboxColor;

        ActionSpec(String key, String name, String shortLabel, String iconName, String xboxLabel, int xboxColor) {
            this.key = key;
            this.name = name;
            this.shortLabel = shortLabel;
            this.iconName = iconName;
            this.xboxLabel = xboxLabel;
            this.xboxColor = xboxColor;
        }
    }

    private static final ActionSpec[] ACTIONS = {
        new ActionSpec("interact", "Usar / Interactuar", "ACT",      "pad_interact",    "A",     Color.rgb(76, 217, 100)),
        new ActionSpec("run",      "Correr / Cancelar",  "RUN",      "pad_run",         "B",     Color.rgb(230, 69, 69)),
        new ActionSpec("aim",      "Apuntar",            "APUNTAR",  "pad_shoot",       "LT",    Color.rgb(206, 214, 224)),
        new ActionSpec("shoot",    "Disparar",           "DISPARAR", "pad_reload",      "RT",    Color.rgb(232, 90, 79)),
        new ActionSpec("reload",   "Recargar",           "RECARGAR", "pad_ammo_reload", "X",     Color.rgb(59, 158, 255)),
        new ActionSpec("lantern",  "Linterna",           "LUZ",      "pad_lantern",     "Y",     Color.rgb(245, 196, 56)),
        new ActionSpec("map",      "Mapa",               "MAP",      "",                "VIEW",  Color.rgb(156, 180, 204)),
        new ActionSpec("inv",      "Inventario",         "INV",      "",                "LB",    Color.rgb(186, 198, 212)),
        new ActionSpec("pause",    "Pausa",              "PAU",      "",                "START", Color.rgb(186, 198, 212)),
    };

    private static ActionSpec findAction(String key) {
        if (key != null) {
            for (ActionSpec a : ACTIONS) {
                if (a.key.equalsIgnoreCase(key)) return a;
            }
        }
        return ACTIONS[0];
    }

    private boolean esCuadrado;
    private int scalePct = 100;
    private int touchStyle = 0; // 0 = Crow Country, 1 = Xbox
    private EditorCanvasView lienzo;
    private TextView lblScale;
    private Button btnEstilo;
    private final Map<String, Bitmap> bmpCache = new HashMap<>();

    private static final class Item {
        final String id;
        final String label;
        final String iconName;
        final boolean isPlate;
        final boolean remappable;
        final float defX, defY;
        final float radiusOrH;
        float x, y;
        String actionKey;
        Bitmap bmp;

        Item(String id, String label, String iconName, boolean isPlate, boolean remappable,
             float defX, float defY, float radiusOrH) {
            this.id = id;
            this.label = label;
            this.iconName = iconName;
            this.isPlate = isPlate;
            this.remappable = remappable;
            this.defX = defX;
            this.defY = defY;
            this.radiusOrH = radiusOrH;
            this.x = defX;
            this.y = defY;
            this.actionKey = id;
        }
    }

    private Item[] items;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        esCuadrado = Estilo.esPantallaCuadrada(this);
        scalePct = Math.max(SCALE_MIN, Math.min(SCALE_MAX, Ajustes.touchScale(this)));
        touchStyle = Ajustes.touchStyle(this);
        items = crearItems(esCuadrado);
        cargarLayoutActual();
        cargarMapaActual();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        ImageView fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = Estilo.fondoPantalla(this);
        if (bgId != 0) fondo.setImageResource(bgId);
        fondo.setAlpha(0.32f);
        root.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        lienzo = new EditorCanvasView(this);
        root.addView(lienzo, new FrameLayout.LayoutParams(-1, -1));

        // Barra superior flotante compacta con scroll horizontal seguro para 4:3
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Estilo.dp(this, 8);
        int padV = Estilo.dp(this, 6);
        bar.setPadding(padH, padV, padH, padV);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(Color.argb(228, 12, 16, 24));
        barBg.setCornerRadius(Estilo.dp(this, 10));
        barBg.setStroke(Estilo.dp(this, 1.5f), Estilo.AMBAR);
        bar.setBackground(barBg);

        TextView tag = new TextView(this);
        tag.setText(esCuadrado ? "4:3" : "16:9");
        tag.setTextColor(Estilo.AMBAR);
        tag.setTextSize(12);
        tag.setTypeface(null, Typeface.BOLD);
        tag.setPadding(Estilo.dp(this, 4), 0, Estilo.dp(this, 6), 0);
        bar.addView(tag);

        Button btnMenos = crearBtnBar("−", () -> ajustarEscala(-SCALE_STEP));
        bar.addView(btnMenos, lpBtn(Estilo.dp(this, 34), Estilo.dp(this, 32)));

        lblScale = new TextView(this);
        lblScale.setTextColor(Estilo.TEXTO);
        lblScale.setTextSize(12.0f);
        lblScale.setTypeface(null, Typeface.BOLD);
        lblScale.setGravity(Gravity.CENTER);
        lblScale.setMinimumWidth(Estilo.dp(this, 44));
        actualizarEscalaLabel();
        bar.addView(lblScale, lpBtn(-2, Estilo.dp(this, 32)));

        Button btnMas = crearBtnBar("+", () -> ajustarEscala(SCALE_STEP));
        bar.addView(btnMas, lpBtn(Estilo.dp(this, 34), Estilo.dp(this, 32)));

        bar.addView(crearSep());

        btnEstilo = crearBtnBar("", () -> {
            touchStyle = (touchStyle == 0 ? 1 : 0);
            actualizarEstiloLabel();
            if (lienzo != null) lienzo.invalidate();
        });
        actualizarEstiloLabel();
        bar.addView(btnEstilo, lpBtn(-2, Estilo.dp(this, 32)));

        bar.addView(crearSep());

        Button btnReset = crearBtnBar(Idioma.t(this, "Restablecer"), this::restablecer);
        bar.addView(btnReset, lpBtn(-2, Estilo.dp(this, 32)));

        Button btnSave = crearBtnBar(Idioma.t(this, "Guardar"), this::guardarYSalir);
        btnSave.setTextColor(Color.rgb(255, 228, 152));
        bar.addView(btnSave, lpBtn(-2, Estilo.dp(this, 32)));

        Button btnCancel = crearBtnBar(Idioma.t(this, "Cancelar"), () -> {
            setResult(RESULT_CANCELED);
            finish();
        });
        bar.addView(btnCancel, lpBtn(-2, Estilo.dp(this, 32)));

        hsv.addView(bar, new FrameLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.topMargin = Estilo.dp(this, 10);
        int sideMargin = Estilo.dp(this, 8);
        blp.leftMargin = sideMargin;
        blp.rightMargin = sideMargin;
        root.addView(hsv, blp);

        TextView ayuda = new TextView(this);
        ayuda.setText(Idioma.t(this, "Arrastra para mover · Toca un botón para reasignar · ")
                + (esCuadrado ? "4:3" : "16:9 / 20:9"));
        ayuda.setTextColor(Color.argb(215, 232, 220, 196));
        ayuda.setTextSize(11.5f);
        ayuda.setShadowLayer(4, 0, 1, Color.BLACK);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hlp.bottomMargin = Estilo.dp(this, 10);
        root.addView(ayuda, hlp);

        setContentView(root);
        Estilo.pantallaCompleta(this);
    }

    private View crearSep() {
        View sep = new View(this);
        sep.setBackgroundColor(Color.argb(90, 224, 178, 92));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Estilo.dp(this, 1), Estilo.dp(this, 20));
        slp.leftMargin = Estilo.dp(this, 5);
        slp.rightMargin = Estilo.dp(this, 5);
        sep.setLayoutParams(slp);
        return sep;
    }

    private LinearLayout.LayoutParams lpBtn(int w, int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = Estilo.dp(this, 3);
        lp.rightMargin = Estilo.dp(this, 3);
        return lp;
    }

    private Button crearBtnBar(String txt, Runnable r) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(11.5f);
        b.setTextColor(Estilo.TEXTO);
        b.setPadding(Estilo.dp(this, 8), 0, Estilo.dp(this, 8), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(210, 26, 33, 46));
        bg.setCornerRadius(Estilo.dp(this, 7));
        bg.setStroke(Estilo.dp(this, 1), Color.argb(130, 180, 146, 86));
        b.setBackground(bg);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private void ajustarEscala(int delta) {
        scalePct = Math.max(SCALE_MIN, Math.min(SCALE_MAX, scalePct + delta));
        actualizarEscalaLabel();
        if (lienzo != null) lienzo.invalidate();
    }

    private void actualizarEscalaLabel() {
        if (lblScale != null) lblScale.setText(scalePct + "%");
    }

    private void actualizarEstiloLabel() {
        if (btnEstilo != null) {
            btnEstilo.setText(Idioma.t(this, touchStyle == 1 ? "Estilo: Xbox" : "Estilo: Crow"));
            btnEstilo.setTextColor(touchStyle == 1 ? Color.rgb(130, 230, 150) : Color.rgb(248, 224, 174));
        }
    }

    private Bitmap obtenerBmp(String name) {
        if (name == null || name.isEmpty()) return null;
        if (bmpCache.containsKey(name)) return bmpCache.get(name);
        int resId = getResources().getIdentifier(name, "drawable", getPackageName());
        Bitmap b = resId != 0 ? BitmapFactory.decodeResource(getResources(), resId) : null;
        bmpCache.put(name, b);
        return b;
    }

    private Item[] crearItems(boolean is43) {
        Item[] arr;
        if (is43) {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  false, false, 0.155f, 0.775f, 0.115f),
                new Item("interact",   "ACT",      "pad_interact",    false, true,  0.885f, 0.805f, 0.074f),
                new Item("run",        "RUN",      "pad_run",         false, true,  0.745f, 0.835f, 0.058f),
                new Item("aim",        "APUNTAR",  "pad_shoot",       false, true,  0.755f, 0.645f, 0.064f),
                new Item("shoot",      "DISPARAR", "pad_reload",      false, true,  0.890f, 0.615f, 0.068f),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", false, true,  0.895f, 0.455f, 0.052f),
                new Item("lantern",    "LUZ",      "pad_lantern",     false, true,  0.105f, 0.455f, 0.056f),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     true,  false, 0.340f, 0.085f, 0.078f),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       true,  false, 0.660f, 0.085f, 0.078f),
            };
        } else {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  false, false, 0.135f, 0.745f, 0.125f),
                new Item("interact",   "ACT",      "pad_interact",    false, true,  0.895f, 0.800f, 0.080f),
                new Item("run",        "RUN",      "pad_run",         false, true,  0.790f, 0.830f, 0.062f),
                new Item("aim",        "APUNTAR",  "pad_shoot",       false, true,  0.800f, 0.635f, 0.066f),
                new Item("shoot",      "DISPARAR", "pad_reload",      false, true,  0.900f, 0.600f, 0.072f),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", false, true,  0.905f, 0.435f, 0.056f),
                new Item("lantern",    "LUZ",      "pad_lantern",     false, true,  0.095f, 0.435f, 0.058f),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     true,  false, 0.380f, 0.090f, 0.088f),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       true,  false, 0.620f, 0.090f, 0.088f),
            };
        }
        // Precarga de todos los iconos posibles (incluidos los intercambiables)
        for (ActionSpec a : ACTIONS) obtenerBmp(a.iconName);
        for (Item it : arr) it.bmp = obtenerBmp(it.iconName);
        return arr;
    }

    private void cargarLayoutActual() {
        String raw = esCuadrado ? Ajustes.touchLayout43(this) : Ajustes.touchLayout169(this);
        if (raw == null || raw.isEmpty()) return;
        Map<String, float[]> parsed = new HashMap<>();
        for (String e : raw.split(";")) {
            int eq = e.indexOf('=');
            if (eq <= 0) continue;
            String id = e.substring(0, eq).trim();
            String val = e.substring(eq + 1).trim();
            int comma = val.indexOf(',');
            if (comma <= 0) continue;
            try {
                float x = Float.parseFloat(val.substring(0, comma).trim());
                float y = Float.parseFloat(val.substring(comma + 1).trim());
                parsed.put(id, new float[] { clamp01(x), clamp01(y) });
            } catch (NumberFormatException ignored) {}
        }
        for (Item it : items) {
            float[] p = parsed.get(it.id);
            if (p != null) {
                it.x = p[0];
                it.y = p[1];
            }
        }
    }

    private void cargarMapaActual() {
        String raw = Ajustes.touchMap(this);
        if (raw == null || raw.isEmpty()) return;
        Map<String, String> parsed = new HashMap<>();
        for (String e : raw.split(";")) {
            int eq = e.indexOf('=');
            if (eq <= 0) continue;
            String slot = e.substring(0, eq).trim();
            String act = e.substring(eq + 1).trim();
            if (!slot.isEmpty() && !act.isEmpty()) parsed.put(slot, act);
        }
        for (Item it : items) {
            if (!it.remappable) continue;
            String mapped = parsed.get(it.id);
            if (mapped != null) it.actionKey = findAction(mapped).key;
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.04f, Math.min(0.96f, v));
    }

    private void mostrarSelectorAccion(final int idx) {
        if (idx < 0 || idx >= items.length || !items[idx].remappable) return;
        final Item it = items[idx];
        String[] labels = new String[ACTIONS.length];
        for (int i = 0; i < ACTIONS.length; i++) {
            ActionSpec a = ACTIONS[i];
            String mark = a.key.equals(it.actionKey) ? "  ✓" : "";
            labels[i] = a.xboxLabel + "  ·  " + Idioma.t(this, a.name) + mark;
        }
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Idioma.t(this, "Reasignar botón"))
                .setItems(labels, (d, which) -> {
                    String newKey = ACTIONS[which].key;
                    if (!newKey.equals(it.actionKey)) {
                        String oldKey = it.actionKey;
                        Item other = null;
                        for (Item o : items) {
                            if (o != it && o.remappable && newKey.equals(o.actionKey)) {
                                other = o;
                                break;
                            }
                        }
                        if (other != null) {
                            other.actionKey = oldKey;
                            it.actionKey = newKey;
                            Toast.makeText(this, "⇄ " + Idioma.t(this, "Intercambiado:") + " "
                                    + findAction(newKey).xboxLabel + " ↔ " + findAction(oldKey).xboxLabel,
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            it.actionKey = newKey;
                        }
                        if (lienzo != null) lienzo.invalidate();
                    }
                })
                .create();
        dlg.setOnDismissListener(d -> Estilo.pantallaCompleta(this));
        dlg.show();
    }

    private void restablecer() {
        scalePct = 100;
        for (Item it : items) {
            it.x = it.defX;
            it.y = it.defY;
            if (it.remappable) it.actionKey = it.id;
        }
        actualizarEscalaLabel();
        if (lienzo != null) lienzo.invalidate();
    }

    private void guardarYSalir() {
        StringBuilder sb = new StringBuilder();
        StringBuilder mb = new StringBuilder();
        for (int i = 0; i < items.length; i++) {
            Item it = items[i];
            if (i > 0) sb.append(';');
            sb.append(it.id).append('=')
              .append(String.format(Locale.ROOT, "%.4f,%.4f", clamp01(it.x), clamp01(it.y)));
            if (it.remappable) {
                if (mb.length() > 0) mb.append(';');
                mb.append(it.id).append('=').append(it.actionKey);
            }
        }
        Ajustes.setTouchScale(this, scalePct);
        Ajustes.setTouchStyle(this, touchStyle);
        Ajustes.setTouchMap(this, mb.toString());
        if (esCuadrado) Ajustes.setTouchLayout43(this, sb.toString());
        else Ajustes.setTouchLayout169(this, sb.toString());
        Toast.makeText(this, Idioma.t(this, "Controles táctiles guardados"), Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (getIntent() != null && getIntent().getBooleanExtra("desde_lanzador", false)) {
            MusicaLanzador.entrar(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (getIntent() != null && getIntent().getBooleanExtra("desde_lanzador", false)) {
            MusicaLanzador.asegurar(this);
        }
    }

    @Override
    protected void onStop() {
        if (getIntent() != null && getIntent().getBooleanExtra("desde_lanzador", false)) {
            MusicaLanzador.salir(this);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        for (Bitmap b : bmpCache.values()) {
            if (b != null && !b.isRecycled()) b.recycle();
        }
        bmpCache.clear();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK) {
                setResult(RESULT_CANCELED);
                finish();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Estilo.pantallaCompleta(this);
    }

    private final class EditorCanvasView extends View {
        private final Paint gridPaint = new Paint();
        private final Paint selPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private int dragIdx = -1;
        private float dragOffX, dragOffY;
        private float downX, downY;
        private boolean movedBeyondSlop;
        private final float touchSlop;

        EditorCanvasView(Context c) {
            super(c);
            touchSlop = Estilo.dp(c, 10);
            gridPaint.setColor(Color.argb(36, 224, 178, 92));
            gridPaint.setStrokeWidth(1f);
            selPaint.setStyle(Paint.Style.STROKE);
            selPaint.setColor(Estilo.CIAN);
            selPaint.setStrokeWidth(Estilo.dp(c, 2.2f));
            lblPaint.setColor(Color.rgb(248, 236, 206));
            lblPaint.setTextSize(Estilo.dp(c, 9.5f));
            lblPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblBgPaint.setColor(Color.argb(190, 10, 14, 22));
            ringPaint.setStyle(Paint.Style.STROKE);
            badgePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            badgePaint.setTextAlign(Paint.Align.CENTER);
            shadowPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            shadowPaint.setTextAlign(Paint.Align.CENTER);
            shadowPaint.setColor(Color.argb(190, 0, 0, 0));
        }

        private RectF itemRect(Item it, float w, float h) {
            float minDim = Math.min(w, h);
            float mult = scalePct / 100f;
            float cx = it.x * w;
            float cy = it.y * h;
            if (it.isPlate) {
                float ph = it.radiusOrH * mult * minDim;
                float pw = ph * (240f / 140f);
                return new RectF(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f);
            }
            float r = it.radiusOrH * mult * minDim;
            return new RectF(cx - r, cy - r, cx + r, cy + r);
        }

        private void drawCenteredText(Canvas canvas, String txt, float cx, float cy, float size, int color) {
            Paint.FontMetrics fm;
            badgePaint.setTextSize(size);
            badgePaint.setColor(color);
            shadowPaint.setTextSize(size);
            fm = badgePaint.getFontMetrics();
            float baseY = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(txt, cx, baseY + Estilo.dp(getContext(), 1), shadowPaint);
            canvas.drawText(txt, cx, baseY, badgePaint);
        }

        private void drawXboxStick(Canvas canvas, RectF r, boolean active) {
            float cx = r.centerX(), cy = r.centerY();
            float rad = r.width() * 0.5f;
            fillPaint.setColor(Color.argb(active ? 185 : 148, 22, 26, 34));
            canvas.drawCircle(cx, cy, rad, fillPaint);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 2.5f));
            ringPaint.setColor(Color.argb(active ? 245 : 210, 200, 208, 220));
            canvas.drawCircle(cx, cy, rad - Estilo.dp(getContext(), 1.5f), ringPaint);

            // Marcas cardinales sutiles
            float tIn = rad * 0.72f, tOut = rad * 0.88f;
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.6f));
            ringPaint.setColor(Color.argb(115, 220, 228, 238));
            canvas.drawLine(cx - tOut, cy, cx - tIn, cy, ringPaint);
            canvas.drawLine(cx + tIn, cy, cx + tOut, cy, ringPaint);
            canvas.drawLine(cx, cy - tOut, cx, cy - tIn, ringPaint);
            canvas.drawLine(cx, cy + tIn, cx, cy + tOut, ringPaint);

            // Capuchón central
            float kr = rad * 0.44f;
            fillPaint.setColor(Color.argb(active ? 245 : 220, 42, 48, 58));
            canvas.drawCircle(cx, cy, kr, fillPaint);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.6f));
            ringPaint.setColor(Color.argb(200, 170, 180, 194));
            canvas.drawCircle(cx, cy, kr - Estilo.dp(getContext(), 1), ringPaint);
        }

        private void drawXboxPlate(Canvas canvas, RectF r, Item it, boolean active) {
            float cr = r.height() * 0.42f;
            fillPaint.setColor(Color.argb(active ? 230 : 200, 22, 26, 34));
            canvas.drawRoundRect(r, cr, cr, fillPaint);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.8f));
            ringPaint.setColor(Color.argb(active ? 235 : 175, 170, 180, 196));
            canvas.drawRoundRect(r, cr, cr, ringPaint);
            canvas.drawLine(r.centerX(), r.top + r.height() * 0.22f, r.centerX(), r.bottom - r.height() * 0.22f, ringPaint);

            String left = it.id.equals("map_inv") ? "MAP" : "PAU";
            String right = it.id.equals("map_inv") ? "INV" : "MENU";
            float ts = r.height() * 0.34f;
            drawCenteredText(canvas, left, r.left + r.width() * 0.25f, r.centerY(), ts, Color.rgb(240, 244, 248));
            drawCenteredText(canvas, right, r.left + r.width() * 0.75f, r.centerY(), ts, Color.rgb(240, 244, 248));
        }

        private void drawStyledCircle(Canvas canvas, RectF r, String txt, int ringColor, int txtColor, boolean active) {
            float cx = r.centerX(), cy = r.centerY();
            float rad = r.width() * 0.5f;
            fillPaint.setColor(Color.argb(active ? 245 : 215, 24, 28, 36));
            canvas.drawCircle(cx, cy, rad, fillPaint);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 2.6f));
            ringPaint.setColor(ringColor);
            canvas.drawCircle(cx, cy, rad - Estilo.dp(getContext(), 1.6f), ringPaint);

            float ts = txt.length() <= 1 ? rad * 0.92f
                    : (txt.length() == 2 ? rad * 0.68f
                    : (txt.length() <= 3 ? rad * 0.54f : rad * 0.38f));
            drawCenteredText(canvas, txt, cx, cy, ts, txtColor);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Cuadrícula sutil de referencia
            for (int i = 1; i < 8; i++) {
                float gx = w * i / 8f;
                canvas.drawLine(gx, 0, gx, h, gridPaint);
            }
            for (int i = 1; i < 6; i++) {
                float gy = h * i / 6f;
                canvas.drawLine(0, gy, w, gy, gridPaint);
            }

            DisplayMetrics dm = getResources().getDisplayMetrics();
            float pillPad = 4f * dm.density;
            for (int i = 0; i < items.length; i++) {
                Item it = items[i];
                RectF r = itemRect(it, w, h);
                boolean active = (i == dragIdx);
                String pillTxt = it.label;

                if (it.remappable) {
                    ActionSpec spec = findAction(it.actionKey);
                    pillTxt = touchStyle == 1
                            ? Idioma.t(getContext(), spec.name)
                            : Idioma.t(getContext(), spec.shortLabel);
                    if (touchStyle == 1) {
                        int tc = spec.xboxLabel.length() <= 1 ? spec.xboxColor : Color.rgb(245, 247, 250);
                        drawStyledCircle(canvas, r, spec.xboxLabel, spec.xboxColor, tc, active);
                    } else {
                        Bitmap b = obtenerBmp(spec.iconName);
                        if (b != null) {
                            dst.set(r);
                            bmpPaint.setAlpha(active ? 255 : 225);
                            canvas.drawBitmap(b, null, dst, bmpPaint);
                        } else {
                            drawStyledCircle(canvas, r, spec.shortLabel, Estilo.AMBAR, Color.rgb(248, 226, 174), active);
                        }
                    }
                } else if (touchStyle == 1) {
                    if (it.isPlate) drawXboxPlate(canvas, r, it, active);
                    else drawXboxStick(canvas, r, active);
                } else {
                    if (it.bmp != null) {
                        dst.set(r);
                        bmpPaint.setAlpha(active ? 255 : 220);
                        canvas.drawBitmap(it.bmp, null, dst, bmpPaint);
                    } else {
                        canvas.drawOval(r, lblBgPaint);
                    }
                }

                if (active) {
                    if (it.isPlate) canvas.drawRoundRect(r, 12f, 12f, selPaint);
                    else canvas.drawOval(r, selPaint);
                }
                float tw = lblPaint.measureText(pillTxt);
                float ly = r.bottom + Estilo.dp(getContext(), 11);
                if (ly > h - Estilo.dp(getContext(), 22)) ly = r.top - Estilo.dp(getContext(), 4);
                RectF pill = new RectF(r.centerX() - tw * 0.5f - pillPad, ly - Estilo.dp(getContext(), 10),
                        r.centerX() + tw * 0.5f + pillPad, ly + Estilo.dp(getContext(), 3));
                canvas.drawRoundRect(pill, 6f, 6f, lblBgPaint);
                canvas.drawText(pillTxt, r.centerX(), ly, lblPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return false;
            float tx = ev.getX();
            float ty = ev.getY();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragIdx = -1;
                    movedBeyondSlop = false;
                    downX = tx;
                    downY = ty;
                    float bestDist = Float.MAX_VALUE;
                    for (int i = items.length - 1; i >= 0; i--) {
                        RectF r = itemRect(items[i], w, h);
                        float pad = Estilo.dp(getContext(), 8);
                        if (tx >= r.left - pad && tx <= r.right + pad && ty >= r.top - pad && ty <= r.bottom + pad) {
                            float dx = tx - r.centerX();
                            float dy = ty - r.centerY();
                            float d = dx * dx + dy * dy;
                            if (d < bestDist) {
                                bestDist = d;
                                dragIdx = i;
                                dragOffX = r.centerX() - tx;
                                dragOffY = r.centerY() - ty;
                            }
                        }
                    }
                    invalidate();
                    return dragIdx >= 0;
                case MotionEvent.ACTION_MOVE:
                    if (dragIdx >= 0) {
                        if (!movedBeyondSlop) {
                            float mx = tx - downX;
                            float my = ty - downY;
                            if (mx * mx + my * my > touchSlop * touchSlop) {
                                movedBeyondSlop = true;
                            }
                        }
                        if (movedBeyondSlop) {
                            Item it = items[dragIdx];
                            it.x = clamp01((tx + dragOffX) / w);
                            it.y = clamp01((ty + dragOffY) / h);
                            invalidate();
                        }
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (dragIdx >= 0) {
                        int tapped = dragIdx;
                        boolean wasTap = !movedBeyondSlop;
                        dragIdx = -1;
                        movedBeyondSlop = false;
                        invalidate();
                        if (wasTap && items[tapped].remappable) {
                            mostrarSelectorAccion(tapped);
                        }
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    dragIdx = -1;
                    movedBeyondSlop = false;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(ev);
        }
    }
}
