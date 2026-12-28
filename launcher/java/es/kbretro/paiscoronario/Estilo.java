package es.kbretro.paiscoronario;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/** Aspecto común del lanzador, opciones, menú rápido y backup con los marcos metálicos
 *  oxidados y remachados de Crow Country. */
final class Estilo {
    private Estilo() {}

    static final int FONDO   = Color.rgb(10, 12, 18);
    static final int PANEL   = Color.argb(232, 18, 22, 28);
    static final int CONTROL = Color.rgb(34, 40, 56);
    static final int CARMESI = Color.rgb(196, 44, 58);
    static final int AMBAR   = Color.rgb(240, 168, 64);
    static final int CIAN    = Color.rgb(255, 206, 102); // acento cálido ámbar brillante para foco
    static final int TEXTO   = Color.rgb(244, 240, 230);
    static final int TENUE   = Color.rgb(176, 178, 184);

    private static final Map<String, Bitmap> CACHE_BMP = new HashMap<>();

    static boolean esPantallaCuadrada(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int ancho = Math.max(dm.widthPixels, dm.heightPixels);
        int alto = Math.max(1, Math.min(dm.widthPixels, dm.heightPixels));
        return ((float) ancho / alto) < 1.5f;
    }

    static int fondoPantalla(Context c) {
        String nombre = esPantallaCuadrada(c) ? "fondo_cuadrado" : "fondo_panoramico";
        return c.getResources().getIdentifier(nombre, "drawable", c.getPackageName());
    }

    /** Tamaño del panel adaptado a la proporción real de los marcos 4:3 y 16:9. */
    static int[] tamanoPanel(Context c, boolean compacto) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        if (esPantallaCuadrada(c)) {
            if (compacto) {
                return new int[] {
                    Math.min(dp(c, 490), Math.round(w * 0.88f)),
                    Math.min(dp(c, 440), Math.round(h * 0.88f))
                };
            }
            return new int[] { Math.round(w * 0.92f), Math.round(h * 0.90f) };
        }
        if (compacto) {
            return new int[] {
                Math.min(dp(c, 560), Math.round(w * 0.74f)),
                Math.min(dp(c, 400), Math.round(h * 0.88f))
            };
        }
        return new int[] {
            Math.min(dp(c, 720), Math.round(w * 0.84f)),
            Math.min(dp(c, 450), Math.round(h * 0.90f))
        };
    }

    private static Bitmap cargarBmp(Context c, String nombre) {
        if (CACHE_BMP.containsKey(nombre)) return CACHE_BMP.get(nombre);
        int id = c.getResources().getIdentifier(nombre, "drawable", c.getPackageName());
        if (id == 0) {
            CACHE_BMP.put(nombre, null);
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        Bitmap b = BitmapFactory.decodeResource(c.getResources(), id, opts);
        CACHE_BMP.put(nombre, b);
        return b;
    }

    /** Dibuja un marco 9-slice escalando solo el centro para mantener remaches y esquinas nítidos. */
    private static final class NineSliceDrawable extends Drawable {
        private final Bitmap bmp;
        private final int sL, sT, sR, sB;
        private final int dL, dT, dR, dB;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect src = new Rect();
        private final Rect dst = new Rect();

        NineSliceDrawable(Bitmap bmp, int sL, int sT, int sR, int sB, int dL, int dT, int dR, int dB) {
            this.bmp = bmp;
            this.sL = sL;
            this.sT = sT;
            this.sR = sR;
            this.sB = sB;
            this.dL = dL;
            this.dT = dT;
            this.dR = dR;
            this.dB = dB;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (bmp == null || bmp.isRecycled() || b.isEmpty()) return;
            int bw = bmp.getWidth(), bh = bmp.getHeight();
            int dl = Math.min(dL, b.width() / 2);
            int dr = Math.min(dR, b.width() - dl);
            int dt = Math.min(dT, b.height() / 2);
            int db = Math.min(dB, b.height() - dt);

            int[] sx = { 0, sL, bw - sR, bw };
            int[] sy = { 0, sT, bh - sB, bh };
            int[] dx = { b.left, b.left + dl, b.right - dr, b.right };
            int[] dy = { b.top, b.top + dt, b.bottom - db, b.bottom };

            for (int row = 0; row < 3; row++) {
                if (dy[row + 1] <= dy[row] || sy[row + 1] <= sy[row]) continue;
                for (int col = 0; col < 3; col++) {
                    if (dx[col + 1] <= dx[col] || sx[col + 1] <= sx[col]) continue;
                    src.set(sx[col], sy[row], sx[col + 1], sy[row + 1]);
                    dst.set(dx[col], dy[row], dx[col + 1], dy[row + 1]);
                    canvas.drawBitmap(bmp, src, dst, paint);
                }
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Marco discreto y nítido para cada icono del lanzador (corchetes dorados + flecha superior al enfocar). */
    static final class MarcoIconoLanzadorDrawable extends Drawable {
        private final float radius;
        private final float thinStroke;
        private final float bracketStroke;
        private final float chevW;
        private final float chevH;
        private final float inset;
        private boolean seleccionado;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chevPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path chevPath = new Path();

        MarcoIconoLanzadorDrawable(Context c) {
            this.radius = dp(c, 10);
            this.thinStroke = dp(c, 1);
            this.bracketStroke = dp(c, 2.3f);
            this.chevW = dp(c, 5.5f);
            this.chevH = dp(c, 4.5f);
            this.inset = dp(c, 2);

            fillPaint.setStyle(Paint.Style.FILL);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(thinStroke);

            bracketPaint.setStyle(Paint.Style.STROKE);
            bracketPaint.setStrokeWidth(bracketStroke);
            bracketPaint.setStrokeCap(Paint.Cap.SQUARE);
            bracketPaint.setColor(CIAN);

            chevPaint.setStyle(Paint.Style.FILL);
            chevPaint.setColor(CIAN);
        }

        void setSeleccionado(boolean sel) {
            if (this.seleccionado != sel) {
                this.seleccionado = sel;
                invalidateSelf();
            }
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;

            rf.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            if (seleccionado) {
                fillPaint.setColor(Color.argb(185, 18, 16, 16));
                rimPaint.setColor(Color.argb(110, 240, 168, 64));
            } else {
                fillPaint.setColor(Color.argb(95, 10, 14, 22));
                rimPaint.setColor(Color.argb(75, 130, 112, 86));
            }
            canvas.drawRoundRect(rf, radius, radius, fillPaint);
            canvas.drawRoundRect(rf, radius, radius, rimPaint);

            if (seleccionado) {
                float arm = Math.min(rf.width(), rf.height()) * 0.22f;
                float l = rf.left;
                float t = rf.top;
                float r = rf.right;
                float bt = rf.bottom;
                // Esquinas tácticas ┌ ┐ └ ┘
                canvas.drawLine(l, t, l + arm, t, bracketPaint);
                canvas.drawLine(l, t, l, t + arm, bracketPaint);
                canvas.drawLine(r - arm, t, r, t, bracketPaint);
                canvas.drawLine(r, t, r, t + arm, bracketPaint);
                canvas.drawLine(l, bt, l + arm, bt, bracketPaint);
                canvas.drawLine(l, bt - arm, l, bt, bracketPaint);
                canvas.drawLine(r - arm, bt, r, bt, bracketPaint);
                canvas.drawLine(r, bt - arm, r, bt, bracketPaint);

                // Pequeño puntero ▼ centrado en el borde superior
                float cx = rf.centerX();
                chevPath.reset();
                chevPath.moveTo(cx - chevW, t - inset * 0.5f);
                chevPath.lineTo(cx + chevW, t - inset * 0.5f);
                chevPath.lineTo(cx, t + chevH);
                chevPath.close();
                canvas.drawPath(chevPath, chevPaint);
            }
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
            bracketPaint.setAlpha(alpha);
            chevPaint.setAlpha(alpha);
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter cf) {
            rimPaint.setColorFilter(cf);
            bracketPaint.setColorFilter(cf);
            chevPaint.setColorFilter(cf);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** ScrollView con desplazamiento animado y centrado suave al navegar con mando. */
    static final class SmoothScrollView extends ScrollView {
        private ValueAnimator anim;
        private final Rect tmpRect = new Rect();
        private boolean controlManual = true;

        SmoothScrollView(Context c) {
            super(c);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setVerticalScrollBarEnabled(true);
            setSmoothScrollingEnabled(true);
            setFocusable(false);
            setClipChildren(false);
            setClipToPadding(false);
        }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
            return controlManual ? 0 : super.computeScrollDeltaToGetChildRectOnScreen(rect);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && anim != null) {
                anim.cancel();
            }
            return super.onTouchEvent(ev);
        }

        void cancelarAnim() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
        }

        void centrarSuave(View target) {
            if (target == null || getChildCount() == 0) return;
            post(() -> {
                if (getChildCount() == 0) return;
                View child = getChildAt(0);
                int viewH = getHeight() - getPaddingTop() - getPaddingBottom();
                int contentH = child.getHeight();
                if (viewH <= 0 || contentH <= viewH) {
                    scrollSuaveA(0);
                    return;
                }
                tmpRect.set(0, 0, target.getWidth(), target.getHeight());
                try {
                    offsetDescendantRectToMyCoords(target, tmpRect);
                } catch (IllegalArgumentException ignored) {
                    return;
                }
                int itemCenter = tmpRect.centerY() + getScrollY();
                int desired = itemCenter - (viewH / 2);
                int maxScroll = Math.max(0, contentH - viewH);
                int clamped = Math.max(0, Math.min(maxScroll, desired));
                if (Math.abs(clamped - getScrollY()) > 2) {
                    scrollSuaveA(clamped);
                }
            });
        }

        void scrollSuaveA(int targetY) {
            int startY = getScrollY();
            if (Math.abs(targetY - startY) <= 1) return;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofInt(startY, targetY);
            int dist = Math.abs(targetY - startY);
            long dur = Math.max(150L, Math.min(240L, 120L + dist / 4));
            anim.setDuration(dur);
            anim.setInterpolator(new DecelerateInterpolator(2.2f));
            anim.addUpdateListener(a -> scrollTo(0, (Integer) a.getAnimatedValue()));
            anim.start();
        }
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable fondo(Context c, int color, float radio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radio));
        return g;
    }

    /** Panel principal metálico remachado adaptado a 16:9 o 4:3 (fallback a borde ámbar). */
    static Drawable panel(Context c) {
        boolean cuad = esPantallaCuadrada(c);
        Bitmap bmp = cargarBmp(c, cuad ? "marco_panel_43" : "marco_panel_169");
        if (bmp != null) {
            if (cuad) {
                return new NineSliceDrawable(bmp, 152, 152, 152, 152,
                        dp(c, 44), dp(c, 44), dp(c, 44), dp(c, 44));
            }
            return new NineSliceDrawable(bmp, 96, 96, 96, 96,
                    dp(c, 38), dp(c, 36), dp(c, 38), dp(c, 36));
        }
        bmp = cargarBmp(c, "marco_panel");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 96, 96, 96, 96, dp(c, 38), dp(c, 36), dp(c, 38), dp(c, 36));
        }
        GradientDrawable g = fondo(c, PANEL, 18);
        g.setStroke(dp(c, 2), Color.argb(200, 240, 168, 64));
        return g;
    }

    /** Placa metálica para pestañas y botones (roja activa / gris inactiva). */
    static Drawable pestana(Context c, boolean activa) {
        Bitmap bmp = cargarBmp(c, activa ? "marco_pestana_activa" : "marco_pestana");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 56, 28, 56, 28, dp(c, 18), dp(c, 9), dp(c, 18), dp(c, 9));
        }
        return fondo(c, activa ? Color.argb(190, 176, 36, 44) : Color.argb(140, 34, 40, 56), 10);
    }

    /** Barra metálica remachada con brillo ámbar para filas de opciones. */
    static Drawable fila(Context c) {
        boolean cuad = esPantallaCuadrada(c);
        Bitmap bmp = cargarBmp(c, cuad ? "marco_fila_43" : "marco_fila_169");
        if (bmp != null) {
            if (cuad) {
                return new NineSliceDrawable(bmp, 54, 20, 54, 20, dp(c, 18), dp(c, 7), dp(c, 18), dp(c, 7));
            }
            return new NineSliceDrawable(bmp, 34, 10, 34, 10, dp(c, 16), dp(c, 5), dp(c, 16), dp(c, 5));
        }
        bmp = cargarBmp(c, "marco_fila");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 34, 10, 34, 10, dp(c, 16), dp(c, 5), dp(c, 16), dp(c, 5));
        }
        return fondo(c, Color.argb(145, 30, 36, 48), 10);
    }

    /** Barra ancha metálica para pies de ayuda o encabezados. */
    static Drawable barra(Context c) {
        boolean cuad = esPantallaCuadrada(c);
        Bitmap bmp = cargarBmp(c, cuad ? "marco_barra_43" : "marco_barra_169");
        if (bmp != null) {
            if (cuad) {
                return new NineSliceDrawable(bmp, 64, 22, 64, 22, dp(c, 22), dp(c, 8), dp(c, 22), dp(c, 8));
            }
            return new NineSliceDrawable(bmp, 42, 16, 42, 16, dp(c, 18), dp(c, 7), dp(c, 18), dp(c, 7));
        }
        bmp = cargarBmp(c, "marco_barra");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 42, 16, 42, 16, dp(c, 18), dp(c, 7), dp(c, 18), dp(c, 7));
        }
        return fondo(c, Color.argb(140, 22, 26, 36), 8);
    }

    /** Aviso ámbar con estilo de los ajustes para conflictos o advertencias breves. */
    static TextView avisoBanner(Context c, CharSequence msg) {
        TextView tv = texto(c, msg, 12.5f, Color.rgb(255, 232, 168), true);
        tv.setGravity(Gravity.CENTER);
        tv.setShadowLayer(3, 0, 1, Color.argb(220, 0, 0, 0));
        GradientDrawable bg = fondo(c, Color.argb(238, 62, 28, 14), 8);
        bg.setStroke(dp(c, 1.8f), AMBAR);
        tv.setBackground(bg);
        tv.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        return tv;
    }

    static TextView texto(Context c, CharSequence s, float sp, int color, boolean negrita) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (negrita) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return t;
    }

    static Button boton(Context c, CharSequence s, boolean principal) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, principal ? 15.5f : 14);
        b.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        b.setTextColor(TEXTO);
        b.setShadowLayer(4, 0, 1, Color.argb(200, 0, 0, 0));
        b.setBackground(pestana(c, principal));
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 22), dp(c, 11), dp(c, 22), dp(c, 11));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        foco(b, 8, null);
        return b;
    }

    /** Selección con mando: borde limpio y nítido en ámbar sin halo borroso. */
    static void foco(View v, float radio) {
        foco(v, radio, null);
    }

    static void foco(View v, float radio, Runnable alEnfocar) {
        Context c = v.getContext();
        v.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) {
            v.setDefaultFocusHighlightEnabled(false);
        }
        final GradientDrawable borde = new GradientDrawable();
        borde.setColor(Color.TRANSPARENT);
        borde.setCornerRadius(dp(c, radio));
        borde.setStroke(dp(c, 2.2f), CIAN);
        v.setOnFocusChangeListener((view, tiene) -> {
            if (Build.VERSION.SDK_INT >= 23) {
                view.setForeground(tiene ? borde : null);
            }
            view.setAlpha(tiene ? 1f : 0.94f);
            if (tiene && alEnfocar != null) {
                alEnfocar.run();
            }
        });
    }

    /** ¿Hay un mando físico conectado? */
    static boolean hayMando() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            int src = d.getSources();
            if ((src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    && (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                    && d.getMotionRange(MotionEvent.AXIS_X) != null
                    && d.getMotionRange(MotionEvent.AXIS_Y) != null) {
                return true;
            }
        }
        return false;
    }

    static void sinHaloFoco(View v) {
        if (v == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            v.setDefaultFocusHighlightEnabled(false);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                sinHaloFoco(g.getChildAt(i));
            }
        }
    }

    /** Pantalla completa inmersiva sin barras del sistema, siempre en horizontal (API 24+). */
    @SuppressWarnings("deprecation")
    static void pantallaCompleta(Activity a) {
        a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        Window w = a.getWindow();
        if (w == null) return;
        View decor = w.getDecorView();
        sinHaloFoco(decor);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }
}
