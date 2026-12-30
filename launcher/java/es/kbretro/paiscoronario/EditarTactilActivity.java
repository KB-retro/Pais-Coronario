package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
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

/** Editor táctil interactivo con dos perfiles independientes:
 *  - Crow Country: 9 controles metálicos oxidados con etiquetas.
 *  - Xbox: mando táctil completo (13 controles en cristal ahumado, stick + cruceta +
 *    ABXY + LB/LT + RB/RT + Vista/Menú rápido/Pausa) sin texto descriptivo bajo los botones. */
public final class EditarTactilActivity extends Activity {

    private static final int SCALE_MIN = 75;
    private static final int SCALE_MAX = 130;
    private static final int SCALE_STEP = 5;

    private static final int SHAPE_STICK = 0;
    private static final int SHAPE_DPAD = 1;
    private static final int SHAPE_CIRCLE = 2;
    private static final int SHAPE_PILL = 3;
    private static final int SHAPE_MINI = 4;
    private static final int SHAPE_CROW_PLATE = 5;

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

    // Acciones del modo Crow Country (9)
    private static final ActionSpec[] CROW_ACTIONS = {
        new ActionSpec("interact", "Usar / Interactuar", "ACT",      "pad_interact",    "A",     Color.rgb(76, 217, 100)),
        new ActionSpec("run",      "Correr / Cancelar",  "RUN",      "pad_run",         "B",     Color.rgb(235, 82, 82)),
        new ActionSpec("aim",      "Apuntar",            "APUNTAR",  "pad_shoot",       "LT",    Color.rgb(212, 220, 232)),
        new ActionSpec("shoot",    "Disparar",           "DISPARAR", "pad_reload",      "RT",    Color.rgb(212, 220, 232)),
        new ActionSpec("reload",   "Recargar",           "RECARGAR", "pad_ammo_reload", "X",     Color.rgb(64, 162, 255)),
        new ActionSpec("lantern",  "Linterna",           "LUZ",      "pad_lantern",     "Y",     Color.rgb(248, 200, 58)),
        new ActionSpec("map",      "Mapa",               "MAP",      "",                "⧉",     Color.rgb(196, 206, 220)),
        new ActionSpec("inv",      "Inventario",         "INV",      "",                "LB",    Color.rgb(212, 220, 232)),
        new ActionSpec("pause",    "Pausa",              "PAU",      "",                "☰",     Color.rgb(196, 206, 220)),
    };

    // Acciones del modo mando Xbox completo (10 reasignables)
    private static final ActionSpec[] XBOX_ACTIONS = {
        new ActionSpec("interact", "Usar / Interactuar",           "ACT", "pad_interact", "A",  Color.rgb(86, 222, 114)),
        new ActionSpec("run",      "Correr / Cancelar",            "RUN", "pad_run",      "B",  Color.rgb(242, 88, 88)),
        new ActionSpec("lantern",  "Linterna",                     "LUZ", "pad_lantern",  "X",  Color.rgb(74, 168, 255)),
        new ActionSpec("up",       "Botiquín / Y",                 "Y",   "",             "Y",  Color.rgb(248, 204, 68)),
        new ActionSpec("inv",      "Inventario",                   "INV", "",             "LB", Color.rgb(220, 226, 236)),
        new ActionSpec("lt",       "Gatillo LT (Apuntar)",         "LT",  "",             "LT", Color.rgb(220, 226, 236)),
        new ActionSpec("rb",       "Botón RB",                     "RB",  "",             "RB", Color.rgb(220, 226, 236)),
        new ActionSpec("rt",       "Gatillo RT (Disparo/Recarga)", "RT",  "",             "RT", Color.rgb(220, 226, 236)),
        new ActionSpec("map",      "Mapa",                         "MAP", "",             "⧉",  Color.rgb(212, 220, 232)),
        new ActionSpec("pause",    "Pausa",                        "PAU", "",             "☰",  Color.rgb(212, 220, 232)),
    };

    private static ActionSpec findAction(ActionSpec[] list, String key) {
        if (key != null) {
            for (ActionSpec a : list) {
                if (a.key.equalsIgnoreCase(key)) return a;
            }
        }
        return list[0];
    }

    private boolean esCuadrado;
    private int scalePct = 100;
    private int touchStyle = 0; // 0 = Crow Country, 1 = Xbox
    private boolean crowModificado, xboxModificado, crowReset, xboxReset;
    private EditorCanvasView lienzo;
    private TextView lblScale;
    private Button btnEstilo;
    private TextView ayuda;
    private final Map<String, Bitmap> bmpCache = new HashMap<>();

    private static final class Item {
        final String id;
        final String label;
        final String iconName;
        final int shape;
        final boolean remappable;
        final float defX, defY;
        final float defW, defH; // para STICK/DPAD/CIRCLE defH == radius; para PILL/MINI/CROW_PLATE es width/height
        float x, y;
        String actionKey;
        Bitmap bmp;

        Item(String id, String label, String iconName, int shape, boolean remappable,
             float defX, float defY, float defW, float defH, String defaultAction) {
            this.id = id;
            this.label = label;
            this.iconName = iconName;
            this.shape = shape;
            this.remappable = remappable;
            this.defX = defX;
            this.defY = defY;
            this.defW = defW;
            this.defH = defH;
            this.x = defX;
            this.y = defY;
            this.actionKey = defaultAction;
        }

        boolean isRect() {
            return shape == SHAPE_PILL || shape == SHAPE_MINI || shape == SHAPE_CROW_PLATE;
        }
    }

    private Item[] itemsCrow;
    private Item[] itemsXbox;

    private Item[] itemsActivos() {
        return touchStyle == 1 ? itemsXbox : itemsCrow;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ajustes.recargarDesdeArchivo(this);
        esCuadrado = Estilo.esPantallaCuadrada(this);
        scalePct = Math.max(SCALE_MIN, Math.min(SCALE_MAX, Ajustes.touchScale(this)));
        touchStyle = Ajustes.touchStyle(this);

        itemsCrow = crearItemsCrow(esCuadrado);
        itemsXbox = crearItemsXbox(esCuadrado);
        cargarLayout(itemsCrow, esCuadrado ? Ajustes.touchLayout43(this) : Ajustes.touchLayout169(this));
        cargarMapa(itemsCrow, CROW_ACTIONS, Ajustes.touchMap(this));
        cargarLayout(itemsXbox, esCuadrado ? Ajustes.touchXbox43(this) : Ajustes.touchXbox169(this));
        cargarMapa(itemsXbox, XBOX_ACTIONS, Ajustes.touchXboxMap(this));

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
            actualizarAyudaLabel();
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
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        int sideMargin = Estilo.dp(this, 8);
        blp.leftMargin = sideMargin;
        blp.rightMargin = sideMargin;
        root.addView(hsv, blp);

        ayuda = new TextView(this);
        ayuda.setTextColor(Color.argb(215, 232, 220, 196));
        ayuda.setTextSize(11.5f);
        ayuda.setShadowLayer(4, 0, 1, Color.BLACK);
        actualizarAyudaLabel();
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        hlp.topMargin = Estilo.dp(this, 64);
        root.addView(ayuda, hlp);

        setContentView(root);
        Estilo.pantallaCompleta(this);
    }

    private void actualizarAyudaLabel() {
        if (ayuda != null) {
            ayuda.setText(Idioma.t(this, "Arrastra para mover · Toca un botón para reasignar · ")
                    + (esCuadrado ? "4:3" : "16:9 / 20:9"));
        }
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
            btnEstilo.setTextColor(touchStyle == 1 ? Color.rgb(122, 232, 146) : Color.rgb(248, 224, 174));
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

    private Item[] crearItemsCrow(boolean is43) {
        Item[] arr;
        if (is43) {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  SHAPE_STICK,      false, 0.155f, 0.775f, 0.115f, 0.115f, "stick"),
                new Item("interact",   "ACT",      "pad_interact",    SHAPE_CIRCLE,     true,  0.885f, 0.805f, 0.074f, 0.074f, "interact"),
                new Item("run",        "RUN",      "pad_run",         SHAPE_CIRCLE,     true,  0.745f, 0.835f, 0.058f, 0.058f, "run"),
                new Item("aim",        "APUNTAR",  "pad_shoot",       SHAPE_CIRCLE,     true,  0.755f, 0.645f, 0.064f, 0.064f, "aim"),
                new Item("shoot",      "DISPARAR", "pad_reload",      SHAPE_CIRCLE,     true,  0.890f, 0.615f, 0.068f, 0.068f, "shoot"),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", SHAPE_CIRCLE,     true,  0.895f, 0.455f, 0.052f, 0.052f, "reload"),
                new Item("lantern",    "LUZ",      "pad_lantern",     SHAPE_CIRCLE,     true,  0.105f, 0.455f, 0.056f, 0.056f, "lantern"),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     SHAPE_CROW_PLATE, false, 0.340f, 0.085f, 0.078f * (240f / 140f), 0.078f, "map_inv"),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       SHAPE_CROW_PLATE, false, 0.660f, 0.085f, 0.078f * (240f / 140f), 0.078f, "pause_menu"),
            };
        } else {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  SHAPE_STICK,      false, 0.135f, 0.745f, 0.125f, 0.125f, "stick"),
                new Item("interact",   "ACT",      "pad_interact",    SHAPE_CIRCLE,     true,  0.895f, 0.800f, 0.080f, 0.080f, "interact"),
                new Item("run",        "RUN",      "pad_run",         SHAPE_CIRCLE,     true,  0.790f, 0.830f, 0.062f, 0.062f, "run"),
                new Item("aim",        "APUNTAR",  "pad_shoot",       SHAPE_CIRCLE,     true,  0.800f, 0.635f, 0.066f, 0.066f, "aim"),
                new Item("shoot",      "DISPARAR", "pad_reload",      SHAPE_CIRCLE,     true,  0.900f, 0.600f, 0.072f, 0.072f, "shoot"),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", SHAPE_CIRCLE,     true,  0.905f, 0.435f, 0.056f, 0.056f, "reload"),
                new Item("lantern",    "LUZ",      "pad_lantern",     SHAPE_CIRCLE,     true,  0.095f, 0.435f, 0.058f, 0.058f, "lantern"),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     SHAPE_CROW_PLATE, false, 0.380f, 0.090f, 0.088f * (240f / 140f), 0.088f, "map_inv"),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       SHAPE_CROW_PLATE, false, 0.620f, 0.090f, 0.088f * (240f / 140f), 0.088f, "pause_menu"),
            };
        }
        for (ActionSpec a : CROW_ACTIONS) obtenerBmp(a.iconName);
        for (Item it : arr) it.bmp = obtenerBmp(it.iconName);
        return arr;
    }

    private Item[] crearItemsXbox(boolean is43) {
        if (is43) {
            return new Item[] {
                new Item("stick",     "STICK", "", SHAPE_STICK,  false, 0.155f, 0.745f, 0.115f, 0.115f, "stick"),
                new Item("dpad",      "DPAD",  "", SHAPE_DPAD,   false, 0.340f, 0.820f, 0.085f, 0.085f, "dpad"),
                new Item("btn_y",     "Y",     "", SHAPE_CIRCLE, true,  0.830f, 0.603f, 0.062f, 0.062f, "up"),
                new Item("btn_x",     "X",     "", SHAPE_CIRCLE, true,  0.731f, 0.735f, 0.062f, 0.062f, "lantern"),
                new Item("btn_b",     "B",     "", SHAPE_CIRCLE, true,  0.929f, 0.735f, 0.062f, 0.062f, "run"),
                new Item("btn_a",     "A",     "", SHAPE_CIRCLE, true,  0.830f, 0.867f, 0.062f, 0.062f, "interact"),
                new Item("btn_lt",    "LT",    "", SHAPE_PILL,   true,  0.120f, 0.140f, 0.165f, 0.082f, "lt"),
                new Item("btn_lb",    "LB",    "", SHAPE_PILL,   true,  0.120f, 0.248f, 0.165f, 0.075f, "inv"),
                new Item("btn_rt",    "RT",    "", SHAPE_PILL,   true,  0.880f, 0.140f, 0.165f, 0.082f, "rt"),
                new Item("btn_rb",    "RB",    "", SHAPE_PILL,   true,  0.880f, 0.248f, 0.165f, 0.075f, "rb"),
                new Item("btn_view",  "⧉",     "", SHAPE_MINI,   true,  0.390f, 0.082f, 0.100f, 0.064f, "map"),
                new Item("btn_quick", "⚙",     "", SHAPE_MINI,   false, 0.500f, 0.082f, 0.100f, 0.064f, "quick"),
                new Item("btn_menu",  "☰",     "", SHAPE_MINI,   true,  0.610f, 0.082f, 0.100f, 0.064f, "pause"),
            };
        }
        return new Item[] {
            new Item("stick",     "STICK", "", SHAPE_STICK,  false, 0.125f, 0.720f, 0.130f, 0.130f, "stick"),
            new Item("dpad",      "DPAD",  "", SHAPE_DPAD,   false, 0.275f, 0.805f, 0.095f, 0.095f, "dpad"),
            new Item("btn_y",     "Y",     "", SHAPE_CIRCLE, true,  0.855f, 0.575f, 0.068f, 0.068f, "up"),
            new Item("btn_x",     "X",     "", SHAPE_CIRCLE, true,  0.773f, 0.720f, 0.068f, 0.068f, "lantern"),
            new Item("btn_b",     "B",     "", SHAPE_CIRCLE, true,  0.937f, 0.720f, 0.068f, 0.068f, "run"),
            new Item("btn_a",     "A",     "", SHAPE_CIRCLE, true,  0.855f, 0.865f, 0.068f, 0.068f, "interact"),
            new Item("btn_lt",    "LT",    "", SHAPE_PILL,   true,  0.095f, 0.145f, 0.175f, 0.088f, "lt"),
            new Item("btn_lb",    "LB",    "", SHAPE_PILL,   true,  0.095f, 0.260f, 0.175f, 0.080f, "inv"),
            new Item("btn_rt",    "RT",    "", SHAPE_PILL,   true,  0.905f, 0.145f, 0.175f, 0.088f, "rt"),
            new Item("btn_rb",    "RB",    "", SHAPE_PILL,   true,  0.905f, 0.260f, 0.175f, 0.080f, "rb"),
            new Item("btn_view",  "⧉",     "", SHAPE_MINI,   true,  0.420f, 0.085f, 0.105f, 0.068f, "map"),
            new Item("btn_quick", "⚙",     "", SHAPE_MINI,   false, 0.500f, 0.085f, 0.105f, 0.068f, "quick"),
            new Item("btn_menu",  "☰",     "", SHAPE_MINI,   true,  0.580f, 0.085f, 0.105f, 0.068f, "pause"),
        };
    }

    private void cargarLayout(Item[] list, String raw) {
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
        for (Item it : list) {
            float[] p = parsed.get(it.id);
            if (p != null) {
                it.x = p[0];
                it.y = p[1];
            }
        }
    }

    private void cargarMapa(Item[] list, ActionSpec[] catalog, String raw) {
        if (raw == null || raw.isEmpty()) return;
        Map<String, String> parsed = new HashMap<>();
        for (String e : raw.split(";")) {
            int eq = e.indexOf('=');
            if (eq <= 0) continue;
            String slot = e.substring(0, eq).trim();
            String act = e.substring(eq + 1).trim();
            if (!slot.isEmpty() && !act.isEmpty()) parsed.put(slot, act);
        }
        for (Item it : list) {
            if (!it.remappable) continue;
            String mapped = parsed.get(it.id);
            if (mapped != null) it.actionKey = findAction(catalog, mapped).key;
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.04f, Math.min(0.96f, v));
    }

    private void mostrarSelectorAccion(final int idx) {
        final Item[] list = itemsActivos();
        final ActionSpec[] catalog = touchStyle == 1 ? XBOX_ACTIONS : CROW_ACTIONS;
        if (idx < 0 || idx >= list.length || !list[idx].remappable) return;
        final Item it = list[idx];
        String[] labels = new String[catalog.length];
        for (int i = 0; i < catalog.length; i++) {
            ActionSpec a = catalog[i];
            String mark = a.key.equals(it.actionKey) ? "  ✓" : "";
            labels[i] = a.xboxLabel + "  ·  " + Idioma.t(this, a.name) + mark;
        }
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Idioma.t(this, "Reasignar botón"))
                .setItems(labels, (d, which) -> {
                    String newKey = catalog[which].key;
                    if (!newKey.equals(it.actionKey)) {
                        String oldKey = it.actionKey;
                        Item other = null;
                        for (Item o : list) {
                            if (o != it && o.remappable && newKey.equals(o.actionKey)) {
                                other = o;
                                break;
                            }
                        }
                        if (other != null) {
                            other.actionKey = oldKey;
                            it.actionKey = newKey;
                            Toast.makeText(this, "⇄ " + Idioma.t(this, "Intercambiado:") + " "
                                    + findAction(catalog, newKey).xboxLabel + " ↔ " + findAction(catalog, oldKey).xboxLabel,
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
        Item[] defList = touchStyle == 1 ? crearItemsXbox(esCuadrado) : crearItemsCrow(esCuadrado);
        if (touchStyle == 1) {
            itemsXbox = defList;
            xboxReset = true;
            xboxModificado = false;
        } else {
            itemsCrow = defList;
            crowReset = true;
            crowModificado = false;
        }
        actualizarEscalaLabel();
        if (lienzo != null) lienzo.invalidate();
    }

    private static String serializarLayout(Item[] list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.length; i++) {
            Item it = list[i];
            if (i > 0) sb.append(';');
            sb.append(it.id).append('=')
              .append(String.format(Locale.ROOT, "%.4f,%.4f", clamp01(it.x), clamp01(it.y)));
        }
        return sb.toString();
    }

    private static String serializarMapa(Item[] list) {
        StringBuilder mb = new StringBuilder();
        for (Item it : list) {
            if (!it.remappable) continue;
            if (mb.length() > 0) mb.append(';');
            mb.append(it.id).append('=').append(it.actionKey);
        }
        return mb.toString();
    }

    private void guardarYSalir() {
        Ajustes.setTouchScale(this, scalePct);
        Ajustes.setTouchStyle(this, touchStyle);
        Ajustes.setTouchMap(this, serializarMapa(itemsCrow));
        Ajustes.setTouchXboxMap(this, serializarMapa(itemsXbox));
        if (esCuadrado) {
            if (crowReset) Ajustes.setTouchLayout43(this, "");
            else if (crowModificado) Ajustes.setTouchLayout43(this, serializarLayout(itemsCrow));
            if (xboxReset) Ajustes.setTouchXbox43(this, "");
            else if (xboxModificado) Ajustes.setTouchXbox43(this, serializarLayout(itemsXbox));
        } else {
            if (crowReset) Ajustes.setTouchLayout169(this, "");
            else if (crowModificado) Ajustes.setTouchLayout169(this, serializarLayout(itemsCrow));
            if (xboxReset) Ajustes.setTouchXbox169(this, "");
            else if (xboxModificado) Ajustes.setTouchXbox169(this, serializarLayout(itemsXbox));
        }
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
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                setResult(RESULT_CANCELED);
                finish();
                return true;
            }
            return true;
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
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final Path triPath = new Path();
        private int dragIdx = -1;
        private float dragOffX, dragOffY;
        private float downX, downY;
        private boolean movedBeyondSlop;
        private final float touchSlop;

        EditorCanvasView(Context c) {
            super(c);
            touchSlop = Estilo.dp(c, 10);
            gridPaint.setColor(Color.argb(32, 224, 178, 92));
            gridPaint.setStrokeWidth(1f);
            selPaint.setStyle(Paint.Style.STROKE);
            selPaint.setColor(Estilo.CIAN);
            selPaint.setStrokeWidth(Estilo.dp(c, 2.0f));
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
            shadowPaint.setColor(Color.argb(195, 0, 0, 0));
        }

        private RectF itemRect(Item it, float w, float h) {
            float minDim = Math.min(w, h);
            float mult = scalePct / 100f;
            float cx = it.x * w;
            float cy = it.y * h;
            if (it.isRect()) {
                float pw = it.defW * mult * minDim;
                float ph = it.defH * mult * minDim;
                return new RectF(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f);
            }
            float r = it.defH * mult * minDim;
            return new RectF(cx - r, cy - r, cx + r, cy + r);
        }

        private void drawCenteredText(Canvas canvas, String txt, float cx, float cy, float size, int color) {
            badgePaint.setTextSize(size);
            badgePaint.setColor(color);
            shadowPaint.setTextSize(size);
            Paint.FontMetrics fm = badgePaint.getFontMetrics();
            float baseY = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(txt, cx, baseY + Estilo.dp(getContext(), 1), shadowPaint);
            canvas.drawText(txt, cx, baseY, badgePaint);
        }

        private void drawXboxStick(Canvas canvas, RectF r, boolean active) {
            float cx = r.centerX(), cy = r.centerY();
            float rad = r.width() * 0.5f;
            // Sombra suave exterior
            fillPaint.setShader(new RadialGradient(cx, cy + rad * 0.04f, rad * 1.06f,
                    Color.argb(110, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy + rad * 0.04f, rad * 1.06f, fillPaint);
            // Base de cristal ahumado
            fillPaint.setShader(new LinearGradient(cx, r.top, cx, r.bottom,
                    Color.argb(active ? 150 : 120, 42, 48, 58),
                    Color.argb(active ? 195 : 165, 16, 19, 25), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, rad * 0.96f, fillPaint);
            fillPaint.setShader(null);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.6f));
            ringPaint.setColor(Color.argb(active ? 225 : 155, 224, 232, 242));
            canvas.drawCircle(cx, cy, rad * 0.95f, ringPaint);

            // Marcas direccionales sutiles
            float tIn = rad * 0.72f, tOut = rad * 0.85f;
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.4f));
            ringPaint.setColor(Color.argb(85, 235, 240, 248));
            canvas.drawLine(cx - tOut, cy, cx - tIn, cy, ringPaint);
            canvas.drawLine(cx + tIn, cy, cx + tOut, cy, ringPaint);
            canvas.drawLine(cx, cy - tOut, cx, cy - tIn, ringPaint);
            canvas.drawLine(cx, cy + tIn, cx, cy + tOut, ringPaint);

            // Capuchón 3D cóncavo
            float kr = rad * 0.44f;
            fillPaint.setShader(new LinearGradient(cx, cy - kr, cx, cy + kr,
                    Color.argb(238, 72, 78, 90),
                    Color.argb(242, 24, 28, 36), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, kr, fillPaint);
            fillPaint.setShader(new RadialGradient(cx, cy - kr * 0.1f, kr * 0.78f,
                    Color.argb(60, 0, 0, 0), Color.argb(20, 255, 255, 255), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, kr * 0.72f, fillPaint);
            fillPaint.setShader(null);
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.4f));
            ringPaint.setColor(Color.argb(185, 210, 218, 228));
            canvas.drawCircle(cx, cy, kr - Estilo.dp(getContext(), 0.7f), ringPaint);
        }

        private void drawXboxDpad(Canvas canvas, RectF r, boolean active) {
            float cx = r.centerX(), cy = r.centerY();
            float rad = r.width() * 0.5f;
            float armW = rad * 0.62f;
            float armL = rad * 0.96f;
            float cr = rad * 0.16f;

            fillPaint.setShader(new LinearGradient(cx, cy - armL, cx, cy + armL,
                    Color.argb(active ? 185 : 152, 54, 60, 72),
                    Color.argb(active ? 215 : 185, 18, 21, 28), Shader.TileMode.CLAMP));
            RectF horiz = new RectF(cx - armL, cy - armW * 0.5f, cx + armL, cy + armW * 0.5f);
            RectF vert = new RectF(cx - armW * 0.5f, cy - armL, cx + armW * 0.5f, cy + armL);
            canvas.drawRoundRect(horiz, cr, cr, fillPaint);
            canvas.drawRoundRect(vert, cr, cr, fillPaint);
            fillPaint.setShader(null);

            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.4f));
            ringPaint.setColor(Color.argb(active ? 220 : 145, 220, 228, 238));
            canvas.drawRoundRect(horiz, cr, cr, ringPaint);
            canvas.drawRoundRect(vert, cr, cr, ringPaint);

            // Centro limpio sin costuras
            fillPaint.setColor(Color.argb(active ? 205 : 178, 30, 34, 42));
            canvas.drawCircle(cx, cy, armW * 0.44f, fillPaint);
            // Hendidura circular central
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.0f));
            ringPaint.setColor(Color.argb(95, 200, 210, 222));
            canvas.drawCircle(cx, cy, armW * 0.25f, ringPaint);

            // Triángulos direccionales ▲ ▼ ◀ ▶
            iconPaint.setStyle(Paint.Style.FILL);
            iconPaint.setColor(Color.argb(215, 236, 240, 246));
            float off = rad * 0.64f;
            float ts = rad * 0.14f;
            drawTri(canvas, cx, cy - off, ts, 0);
            drawTri(canvas, cx, cy + off, ts, 1);
            drawTri(canvas, cx - off, cy, ts, 2);
            drawTri(canvas, cx + off, cy, ts, 3);
        }

        private void drawTri(Canvas canvas, float cx, float cy, float s, int dir) {
            triPath.reset();
            if (dir == 0) { // up
                triPath.moveTo(cx, cy - s); triPath.lineTo(cx - s, cy + s * 0.7f); triPath.lineTo(cx + s, cy + s * 0.7f);
            } else if (dir == 1) { // down
                triPath.moveTo(cx, cy + s); triPath.lineTo(cx - s, cy - s * 0.7f); triPath.lineTo(cx + s, cy - s * 0.7f);
            } else if (dir == 2) { // left
                triPath.moveTo(cx - s, cy); triPath.lineTo(cx + s * 0.7f, cy - s); triPath.lineTo(cx + s * 0.7f, cy + s);
            } else { // right
                triPath.moveTo(cx + s, cy); triPath.lineTo(cx - s * 0.7f, cy - s); triPath.lineTo(cx - s * 0.7f, cy + s);
            }
            triPath.close();
            canvas.drawPath(triPath, iconPaint);
        }

        private void drawGlassButtonCircle(Canvas canvas, RectF r, String txt, int accentColor, boolean active, boolean tintedText) {
            float cx = r.centerX(), cy = r.centerY();
            float rad = r.width() * 0.5f;

            // Sombra exterior suave
            fillPaint.setShader(new RadialGradient(cx, cy + rad * 0.06f, rad * 1.06f,
                    Color.argb(120, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy + rad * 0.06f, rad * 1.06f, fillPaint);

            // Cuerpo en cristal ahumado 3D
            int topR = (Color.red(accentColor) + 52 * 4) / 5;
            int topG = (Color.green(accentColor) + 58 * 4) / 5;
            int topB = (Color.blue(accentColor) + 68 * 4) / 5;
            fillPaint.setShader(new LinearGradient(cx, r.top, cx, r.bottom,
                    Color.argb(active ? 235 : 192, topR, topG, topB),
                    Color.argb(active ? 245 : 210, 18, 21, 28), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, rad * 0.94f, fillPaint);
            fillPaint.setShader(null);

            // Brillo superior sutil (efecto domo)
            fillPaint.setColor(Color.argb(active ? 42 : 24, 255, 255, 255));
            canvas.drawOval(new RectF(cx - rad * 0.58f, cy - rad * 0.80f, cx + rad * 0.58f, cy - rad * 0.24f), fillPaint);

            // Bisel metálico con acento Xbox fino
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.8f));
            ringPaint.setColor(Color.argb(active ? 245 : 185,
                    Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            canvas.drawCircle(cx, cy, rad * 0.93f, ringPaint);

            float ts = txt.length() <= 1 ? rad * 0.88f : rad * 0.56f;
            int tc = tintedText
                    ? Color.argb(255, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                    : Color.rgb(245, 247, 250);
            drawCenteredText(canvas, txt, cx, cy, ts, tc);
        }

        private void drawGlassCapsule(Canvas canvas, RectF r, String glyph, boolean active) {
            float cr = r.height() * 0.48f;
            fillPaint.setShader(new LinearGradient(r.centerX(), r.top, r.centerX(), r.bottom,
                    Color.argb(active ? 225 : 178, 58, 64, 76),
                    Color.argb(active ? 235 : 196, 18, 22, 29), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, cr, cr, fillPaint);
            fillPaint.setShader(null);

            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.4f));
            ringPaint.setColor(Color.argb(active ? 235 : 160, 224, 232, 242));
            canvas.drawRoundRect(r, cr, cr, ringPaint);

            if ("⧉".equals(glyph)) {
                drawIconView(canvas, r.centerX(), r.centerY(), r.height() * 0.26f);
            } else if ("☰".equals(glyph)) {
                drawIconMenu(canvas, r.centerX(), r.centerY(), r.height() * 0.26f);
            } else if ("⚙".equals(glyph)) {
                drawIconGear(canvas, r.centerX(), r.centerY(), r.height() * 0.24f);
            } else {
                drawCenteredText(canvas, glyph, r.centerX(), r.centerY(), r.height() * 0.42f, Color.rgb(242, 245, 250));
            }
        }

        private void drawIconView(Canvas canvas, float cx, float cy, float s) {
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.6f));
            ringPaint.setColor(Color.rgb(238, 242, 248));
            canvas.drawRoundRect(new RectF(cx - s * 1.05f, cy - s * 0.85f, cx + s * 0.35f, cy + s * 0.35f), 2f, 2f, ringPaint);
            fillPaint.setColor(Color.argb(230, 32, 36, 44));
            RectF front = new RectF(cx - s * 0.30f, cy - s * 0.30f, cx + s * 1.05f, cy + s * 0.88f);
            canvas.drawRoundRect(front, 2f, 2f, fillPaint);
            canvas.drawRoundRect(front, 2f, 2f, ringPaint);
        }

        private void drawIconMenu(Canvas canvas, float cx, float cy, float s) {
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.8f));
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
            ringPaint.setColor(Color.rgb(238, 242, 248));
            float hw = s * 1.05f;
            float gap = s * 0.65f;
            canvas.drawLine(cx - hw, cy - gap, cx + hw, cy - gap, ringPaint);
            canvas.drawLine(cx - hw, cy, cx + hw, cy, ringPaint);
            canvas.drawLine(cx - hw, cy + gap, cx + hw, cy + gap, ringPaint);
        }

        private void drawIconGear(Canvas canvas, float cx, float cy, float s) {
            ringPaint.setStrokeWidth(Estilo.dp(getContext(), 1.8f));
            ringPaint.setColor(Color.rgb(244, 212, 128));
            canvas.drawCircle(cx, cy, s * 0.72f, ringPaint);
            for (int k = 0; k < 8; k++) {
                double ang = k * Math.PI / 4.0;
                float x0 = cx + (float) Math.cos(ang) * s * 0.82f;
                float y0 = cy + (float) Math.sin(ang) * s * 0.82f;
                float x1 = cx + (float) Math.cos(ang) * s * 1.15f;
                float y1 = cy + (float) Math.sin(ang) * s * 1.15f;
                canvas.drawLine(x0, y0, x1, y1, ringPaint);
            }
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

            Item[] list = itemsActivos();
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float pillPad = 4f * dm.density;

            for (int i = 0; i < list.length; i++) {
                Item it = list[i];
                RectF r = itemRect(it, w, h);
                boolean active = (i == dragIdx);

                if (touchStyle == 1) {
                    // Mando Xbox completo SIN etiquetas/descripciones debajo
                    if (it.shape == SHAPE_STICK) {
                        drawXboxStick(canvas, r, active);
                    } else if (it.shape == SHAPE_DPAD) {
                        drawXboxDpad(canvas, r, active);
                    } else if (it.shape == SHAPE_CIRCLE) {
                        ActionSpec spec = findAction(XBOX_ACTIONS, it.actionKey);
                        boolean tinted = spec.xboxLabel.length() <= 1;
                        drawGlassButtonCircle(canvas, r, spec.xboxLabel, spec.xboxColor, active, tinted);
                    } else if (it.shape == SHAPE_PILL) {
                        ActionSpec spec = findAction(XBOX_ACTIONS, it.actionKey);
                        drawGlassCapsule(canvas, r, spec.xboxLabel, active);
                    } else if (it.shape == SHAPE_MINI) {
                        String glyph = it.remappable ? findAction(XBOX_ACTIONS, it.actionKey).xboxLabel : it.label;
                        drawGlassCapsule(canvas, r, glyph, active);
                    }
                    if (active) {
                        if (it.isRect()) canvas.drawRoundRect(r, r.height() * 0.48f, r.height() * 0.48f, selPaint);
                        else canvas.drawOval(r, selPaint);
                    }
                    continue;
                }

                // Modo Crow Country (mantiene iconos oxidados + etiquetas)
                String pillTxt = it.label;
                if (it.remappable) {
                    ActionSpec spec = findAction(CROW_ACTIONS, it.actionKey);
                    pillTxt = Idioma.t(getContext(), spec.shortLabel);
                    Bitmap b = obtenerBmp(spec.iconName);
                    if (b != null) {
                        dst.set(r);
                        bmpPaint.setAlpha(active ? 255 : 225);
                        canvas.drawBitmap(b, null, dst, bmpPaint);
                    } else {
                        drawGlassButtonCircle(canvas, r, spec.shortLabel, Estilo.AMBAR, active, true);
                    }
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
                    if (it.isRect()) canvas.drawRoundRect(r, 12f, 12f, selPaint);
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
            Item[] list = itemsActivos();
            float tx = ev.getX();
            float ty = ev.getY();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragIdx = -1;
                    movedBeyondSlop = false;
                    downX = tx;
                    downY = ty;
                    float bestDist = Float.MAX_VALUE;
                    for (int i = list.length - 1; i >= 0; i--) {
                        RectF r = itemRect(list[i], w, h);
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
                    if (dragIdx >= 0 && dragIdx < list.length) {
                        if (!movedBeyondSlop) {
                            float mx = tx - downX;
                            float my = ty - downY;
                            if (mx * mx + my * my > touchSlop * touchSlop) {
                                movedBeyondSlop = true;
                            }
                        }
                        if (movedBeyondSlop) {
                            Item it = list[dragIdx];
                            RectF r = itemRect(it, w, h);
                            float minX = Math.min(0.45f, (r.width() * 0.5f) / w);
                            float minY = Math.min(0.45f, (r.height() * 0.5f) / h);
                            float nx = (tx + dragOffX) / w;
                            float ny = (ty + dragOffY) / h;
                            it.x = Math.max(minX, Math.min(1f - minX, nx));
                            it.y = Math.max(minY, Math.min(1f - minY, ny));
                            if (touchStyle == 1) {
                                xboxModificado = true;
                                xboxReset = false;
                            } else {
                                crowModificado = true;
                                crowReset = false;
                            }
                            invalidate();
                        }
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (dragIdx >= 0 && dragIdx < list.length) {
                        int tapped = dragIdx;
                        boolean wasTap = !movedBeyondSlop;
                        dragIdx = -1;
                        movedBeyondSlop = false;
                        invalidate();
                        if (wasTap && list[tapped].remappable) {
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
