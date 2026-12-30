package es.kbretro.paiscoronario;

import android.app.Activity;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Editor táctil interactivo para recolocar y escalar los 9 controles táctiles
 *  independientemente en pantallas panorámicas (16:9 / 20:9) y cuadradas (4:3). */
public final class EditarTactilActivity extends Activity {

    private static final int SCALE_MIN = 75;
    private static final int SCALE_MAX = 130;
    private static final int SCALE_STEP = 5;

    private boolean esCuadrado;
    private int scalePct = 100;
    private EditorCanvasView lienzo;
    private TextView lblScale;

    private static final class Item {
        final String id;
        final String label;
        final String iconName;
        final boolean isPlate;
        final float defX, defY;
        final float radiusOrH;
        float x, y;
        Bitmap bmp;

        Item(String id, String label, String iconName, boolean isPlate,
             float defX, float defY, float radiusOrH) {
            this.id = id;
            this.label = label;
            this.iconName = iconName;
            this.isPlate = isPlate;
            this.defX = defX;
            this.defY = defY;
            this.radiusOrH = radiusOrH;
            this.x = defX;
            this.y = defY;
        }
    }

    private Item[] items;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        esCuadrado = Estilo.esPantallaCuadrada(this);
        scalePct = Math.max(SCALE_MIN, Math.min(SCALE_MAX, Ajustes.touchScale(this)));
        items = crearItems(esCuadrado);
        cargarLayoutActual();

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

        // Barra superior flotante compacta
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Estilo.dp(this, 10);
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
        tag.setPadding(Estilo.dp(this, 4), 0, Estilo.dp(this, 8), 0);
        bar.addView(tag);

        Button btnMenos = crearBtnBar("−", () -> ajustarEscala(-SCALE_STEP));
        bar.addView(btnMenos, lpBtn(Estilo.dp(this, 36), Estilo.dp(this, 32)));

        lblScale = new TextView(this);
        lblScale.setTextColor(Estilo.TEXTO);
        lblScale.setTextSize(12.5f);
        lblScale.setTypeface(null, Typeface.BOLD);
        lblScale.setGravity(Gravity.CENTER);
        lblScale.setMinimumWidth(Estilo.dp(this, 48));
        actualizarEscalaLabel();
        bar.addView(lblScale, lpBtn(-2, Estilo.dp(this, 32)));

        Button btnMas = crearBtnBar("+", () -> ajustarEscala(SCALE_STEP));
        bar.addView(btnMas, lpBtn(Estilo.dp(this, 36), Estilo.dp(this, 32)));

        View sep = new View(this);
        sep.setBackgroundColor(Color.argb(90, 224, 178, 92));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Estilo.dp(this, 1), Estilo.dp(this, 20));
        slp.leftMargin = Estilo.dp(this, 6);
        slp.rightMargin = Estilo.dp(this, 6);
        bar.addView(sep, slp);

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

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.topMargin = Estilo.dp(this, 10);
        root.addView(bar, blp);

        TextView ayuda = new TextView(this);
        ayuda.setText(Idioma.t(this, "Arrastra cada botón a tu gusto  ·  Se guarda para modo ") + (esCuadrado ? "4:3" : "16:9 / 20:9"));
        ayuda.setTextColor(Color.argb(215, 232, 220, 196));
        ayuda.setTextSize(11.5f);
        ayuda.setShadowLayer(4, 0, 1, Color.BLACK);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hlp.bottomMargin = Estilo.dp(this, 10);
        root.addView(ayuda, hlp);

        setContentView(root);
        Estilo.pantallaCompleta(this);
    }

    private LinearLayout.LayoutParams lpBtn(int w, int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = Estilo.dp(this, 4);
        lp.rightMargin = Estilo.dp(this, 4);
        return lp;
    }

    private Button crearBtnBar(String txt, Runnable r) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Estilo.TEXTO);
        b.setPadding(Estilo.dp(this, 9), 0, Estilo.dp(this, 9), 0);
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

    private Item[] crearItems(boolean is43) {
        Item[] arr;
        if (is43) {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  false, 0.155f, 0.775f, 0.115f),
                new Item("interact",   "ACT",      "pad_interact",    false, 0.880f, 0.800f, 0.078f),
                new Item("run",        "RUN",      "pad_run",         false, 0.715f, 0.840f, 0.058f),
                new Item("aim",        "APUNTAR",  "pad_shoot",       false, 0.735f, 0.605f, 0.066f),
                new Item("shoot",      "DISPARAR", "pad_reload",      false, 0.890f, 0.575f, 0.068f),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", false, 0.895f, 0.385f, 0.052f),
                new Item("lantern",    "LUZ",      "pad_lantern",     false, 0.105f, 0.430f, 0.058f),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     true,  0.340f, 0.085f, 0.078f),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       true,  0.660f, 0.085f, 0.078f),
            };
        } else {
            arr = new Item[] {
                new Item("stick",      "STICK",    "pad_stick_base",  false, 0.135f, 0.725f, 0.130f),
                new Item("interact",   "ACT",      "pad_interact",    false, 0.880f, 0.790f, 0.088f),
                new Item("run",        "RUN",      "pad_run",         false, 0.745f, 0.825f, 0.064f),
                new Item("aim",        "APUNTAR",  "pad_shoot",       false, 0.760f, 0.575f, 0.072f),
                new Item("shoot",      "DISPARAR", "pad_reload",      false, 0.885f, 0.545f, 0.076f),
                new Item("reload",     "RECARGAR", "pad_ammo_reload", false, 0.895f, 0.345f, 0.056f),
                new Item("lantern",    "LUZ",      "pad_lantern",     false, 0.100f, 0.375f, 0.062f),
                new Item("map_inv",    "MAP/INV",  "pad_map_inv",     true,  0.380f, 0.090f, 0.090f),
                new Item("pause_menu", "PAU/MENÚ", "pad_pause",       true,  0.620f, 0.090f, 0.090f),
            };
        }
        for (Item it : arr) {
            int resId = getResources().getIdentifier(it.iconName, "drawable", getPackageName());
            if (resId != 0) {
                it.bmp = BitmapFactory.decodeResource(getResources(), resId);
            }
        }
        return arr;
    }

    private void cargarLayoutActual() {
        String raw = esCuadrado ? Ajustes.touchLayout43(this) : Ajustes.touchLayout169(this);
        if (raw == null || raw.isEmpty()) return;
        Map<String, float[]> parsed = new HashMap<>();
        String[] entries = raw.split(";");
        for (String e : entries) {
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

    private static float clamp01(float v) {
        return Math.max(0.04f, Math.min(0.96f, v));
    }

    private void restablecer() {
        scalePct = 100;
        for (Item it : items) {
            it.x = it.defX;
            it.y = it.defY;
        }
        actualizarEscalaLabel();
        if (lienzo != null) lienzo.invalidate();
    }

    private void guardarYSalir() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.length; i++) {
            if (i > 0) sb.append(';');
            Item it = items[i];
            sb.append(it.id).append('=')
              .append(String.format(Locale.ROOT, "%.4f,%.4f", clamp01(it.x), clamp01(it.y)));
        }
        Ajustes.setTouchScale(this, scalePct);
        if (esCuadrado) Ajustes.setTouchLayout43(this, sb.toString());
        else Ajustes.setTouchLayout169(this, sb.toString());
        Toast.makeText(this, Idioma.t(this, "Posición de controles guardada"), Toast.LENGTH_SHORT).show();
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
        if (items != null) {
            for (Item it : items) {
                if (it.bmp != null && !it.bmp.isRecycled()) {
                    it.bmp.recycle();
                    it.bmp = null;
                }
            }
        }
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
        private final RectF dst = new RectF();
        private int dragIdx = -1;
        private float dragOffX, dragOffY;

        EditorCanvasView(Context c) {
            super(c);
            gridPaint.setColor(Color.argb(36, 224, 178, 92));
            gridPaint.setStrokeWidth(1f);
            selPaint.setStyle(Paint.Style.STROKE);
            selPaint.setColor(Estilo.CIAN);
            selPaint.setStrokeWidth(Estilo.dp(c, 2.2f));
            lblPaint.setColor(Color.rgb(248, 236, 206));
            lblPaint.setTextSize(Estilo.dp(c, 10));
            lblPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblBgPaint.setColor(Color.argb(185, 10, 14, 22));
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
                if (it.bmp != null) {
                    dst.set(r);
                    bmpPaint.setAlpha(i == dragIdx ? 255 : 220);
                    canvas.drawBitmap(it.bmp, null, dst, bmpPaint);
                } else {
                    canvas.drawOval(r, lblBgPaint);
                }
                if (i == dragIdx) {
                    if (it.isPlate) canvas.drawRoundRect(r, 12f, 12f, selPaint);
                    else canvas.drawOval(r, selPaint);
                }
                float tw = lblPaint.measureText(it.label);
                float ly = r.bottom + Estilo.dp(getContext(), 11);
                if (ly > h - Estilo.dp(getContext(), 22)) ly = r.top - Estilo.dp(getContext(), 4);
                RectF pill = new RectF(r.centerX() - tw * 0.5f - pillPad, ly - Estilo.dp(getContext(), 10),
                        r.centerX() + tw * 0.5f + pillPad, ly + Estilo.dp(getContext(), 3));
                canvas.drawRoundRect(pill, 6f, 6f, lblBgPaint);
                canvas.drawText(it.label, r.centerX(), ly, lblPaint);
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
                        Item it = items[dragIdx];
                        it.x = clamp01((tx + dragOffX) / w);
                        it.y = clamp01((ty + dragOffY) / h);
                        invalidate();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragIdx = -1;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(ev);
        }
    }
}
