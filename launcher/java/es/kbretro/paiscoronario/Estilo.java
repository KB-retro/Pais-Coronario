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

    /** Panel: esquinas a escala uniforme y bordes en mosaico, para que los remaches sigan redondos. */
    private static final class PanelDrawable extends Drawable {
        private final Bitmap bmp;
        private final int s;                 // grosor del borde en el PNG
        private final int d;                 // esquina en pantalla
        private final int g;                 // grosor del marco en el PNG, sin el interior
        private final int tx0, tx1, ly0, ly1; // un periodo de remaches (horizontal y vertical)
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect src = new Rect();
        private final RectF dst = new RectF();

        PanelDrawable(Bitmap bmp, int s, int g, int d, int tx0, int tx1, int ly0, int ly1) {
            this.bmp = bmp; this.s = s; this.g = g; this.d = d;
            this.tx0 = tx0; this.tx1 = tx1; this.ly0 = ly0; this.ly1 = ly1;
        }

        private void trozo(Canvas c, int l, int t, int r, int b, float dl, float dt, float dr, float db) {
            src.set(l, t, r, b);
            dst.set(dl, dt, dr, db);
            c.drawBitmap(bmp, src, dst, paint);
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (bmp.isRecycled() || b.isEmpty()) return;
            int bw = bmp.getWidth(), bh = bmp.getHeight();
            int k = Math.min(d, Math.min(b.width(), b.height()) / 2);
            float esc = k / (float) s;
            int l = b.left, t = b.top, r = b.right, bt = b.bottom;

            float m = g * esc;
            trozo(c, g, g, bw - g, bh - g, l + m, t + m, r - m, bt - m);

            float largo = b.width() - 2 * k;
            if (largo > 0) {
                int n = Math.max(1, Math.round(largo / ((tx1 - tx0) * esc)));
                for (int i = 0; i < n; i++) {
                    float x0 = l + k + largo * i / n, x1 = l + k + largo * (i + 1) / n;
                    trozo(c, tx0, 0, tx1, g, x0, t, x1, t + m);
                    trozo(c, tx0, bh - g, tx1, bh, x0, bt - m, x1, bt);
                }
            }
            float alto = b.height() - 2 * k;
            if (alto > 0) {
                int n = Math.max(1, Math.round(alto / ((ly1 - ly0) * esc)));
                for (int i = 0; i < n; i++) {
                    float y0 = t + k + alto * i / n, y1 = t + k + alto * (i + 1) / n;
                    trozo(c, 0, ly0, g, ly1, l, y0, l + m, y1);
                    trozo(c, bw - g, ly0, bw, ly1, r - m, y0, r, y1);
                }
            }

            trozo(c, 0, 0, s, s, l, t, l + k, t + k);
            trozo(c, bw - s, 0, bw, s, r - k, t, r, t + k);
            trozo(c, 0, bh - s, s, bh, l, bt - k, l + k, bt);
            trozo(c, bw - s, bh - s, bw, bh, r - k, bt - k, r, bt);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Filas, barras y pestañas: los extremos escalan según la altura (sin deformar); solo se estira el centro.
     *  Al enfocar dibuja un halo dorado de tres capas siguiendo exactamente el contorno octogonal biselado. */
    private static final class ExtremosDrawable extends Drawable {
        private final Bitmap bmp;
        private final int cap;
        private final float chamferXRatio;
        private final float chamferYRatio;
        private final float inset;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint haloOuter = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint haloMid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint haloCore = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect src = new Rect();
        private final RectF dst = new RectF();
        private final Path contourPath = new Path();
        private boolean enfocado;

        ExtremosDrawable(Context c, Bitmap bmp, int cap, float chamferXRatio, float chamferYRatio) {
            this.bmp = bmp;
            this.cap = cap;
            this.chamferXRatio = chamferXRatio;
            this.chamferYRatio = chamferYRatio;
            this.inset = Math.max(1f, dp(c, 1.5f));

            haloOuter.setStyle(Paint.Style.STROKE);
            haloOuter.setStrokeJoin(Paint.Join.ROUND);
            haloOuter.setStrokeWidth(dp(c, 5.2f));
            haloOuter.setColor(Color.argb(95, 255, 192, 64));

            haloMid.setStyle(Paint.Style.STROKE);
            haloMid.setStrokeJoin(Paint.Join.ROUND);
            haloMid.setStrokeWidth(dp(c, 3.0f));
            haloMid.setColor(Color.argb(175, 255, 210, 96));

            haloCore.setStyle(Paint.Style.STROKE);
            haloCore.setStrokeJoin(Paint.Join.ROUND);
            haloCore.setStrokeWidth(dp(c, 1.5f));
            haloCore.setColor(Color.rgb(255, 236, 158));
        }

        void setEnfocado(boolean v) {
            if (enfocado != v) {
                enfocado = v;
                invalidateSelf();
            }
        }

        private void trozo(Canvas c, int l, int r, float dl, float dr) {
            Rect b = getBounds();
            src.set(l, 0, r, bmp.getHeight());
            dst.set(dl, b.top, dr, b.bottom);
            c.drawBitmap(bmp, src, dst, paint);
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (bmp == null || bmp.isRecycled() || b.isEmpty()) return;
            int bw = bmp.getWidth();
            float w = Math.min(cap * (b.height() / (float) bmp.getHeight()), b.width() / 2f);
            trozo(c, cap, bw - cap, b.left + w, b.right - w);
            trozo(c, 0, cap, b.left, b.left + w);
            trozo(c, bw - cap, bw, b.right - w, b.right);

            if (enfocado) {
                float l = b.left + inset;
                float t = b.top + inset;
                float r = b.right - inset;
                float bt = b.bottom - inset;
                if (r > l && bt > t) {
                    float h = bt - t;
                    float cx = Math.min(chamferXRatio * h, (r - l) * 0.45f);
                    float cy = Math.min(chamferYRatio * h, h * 0.45f);
                    contourPath.reset();
                    contourPath.moveTo(l + cx, t);
                    contourPath.lineTo(r - cx, t);
                    contourPath.lineTo(r, t + cy);
                    contourPath.lineTo(r, bt - cy);
                    contourPath.lineTo(r - cx, bt);
                    contourPath.lineTo(l + cx, bt);
                    contourPath.lineTo(l, bt - cy);
                    contourPath.lineTo(l, t + cy);
                    contourPath.close();
                    c.drawPath(contourPath, haloOuter);
                    c.drawPath(contourPath, haloMid);
                    c.drawPath(contourPath, haloCore);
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

        private int animTargetY;

        SmoothScrollView(Context c) {
            super(c);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setVerticalScrollBarEnabled(true);
            setScrollbarFadingEnabled(true);
            setVerticalFadingEdgeEnabled(true);
            setFadingEdgeLength(dp(c, 14));
            setSmoothScrollingEnabled(true);
            setFocusable(false);
            setClipChildren(true);
            setClipToPadding(true);
        }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
            return controlManual ? 0 : super.computeScrollDeltaToGetChildRectOnScreen(rect);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && anim != null) {
                anim.cancel();
                animTargetY = getScrollY();
            }
            return super.onTouchEvent(ev);
        }

        void cancelarAnim() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            animTargetY = getScrollY();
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
                int top = 0;
                View cur = target;
                while (cur != null && cur != child) {
                    top += cur.getTop();
                    cur = (cur.getParent() instanceof View) ? (View) cur.getParent() : null;
                }
                if (cur != child) return;
                int bottom = top + target.getHeight();
                int margen = dp(getContext(), 6);
                int maxScroll = Math.max(0, contentH - viewH);
                int baseY = (anim != null && anim.isRunning()) ? animTargetY : getScrollY();

                int desired = baseY;
                if (top <= dp(getContext(), 22)) {
                    desired = 0;
                } else if (contentH - bottom <= dp(getContext(), 26)) {
                    desired = maxScroll;
                } else if (top - margen < baseY) {
                    desired = top - margen;
                } else if (bottom + margen > baseY + viewH) {
                    desired = bottom + margen - viewH;
                }

                int clamped = Math.max(0, Math.min(maxScroll, desired));
                if (Math.abs(clamped - baseY) > 1) {
                    scrollSuaveA(clamped);
                }
            });
        }

        void scrollSuaveA(int targetY) {
            int startY = getScrollY();
            animTargetY = targetY;
            if (Math.abs(targetY - startY) <= 1) return;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofInt(startY, targetY);
            int dist = Math.abs(targetY - startY);
            long dur = Math.max(180L, Math.min(260L, 140L + dist / 3));
            anim.setDuration(dur);
            anim.setInterpolator(new DecelerateInterpolator(2.0f));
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
            return cuad
                    ? new PanelDrawable(bmp, 152, 92, dp(c, 44), 235, 321, 287, 425)
                    : new PanelDrawable(bmp, 96, 64, dp(c, 38), 168, 246, 205, 278);
        }
        GradientDrawable g = fondo(c, PANEL, 18);
        g.setStroke(dp(c, 2), Color.argb(200, 240, 168, 64));
        return g;
    }

    /** Placa metálica para pestañas y botones: roja cuando es activa/principal, gris si no; halo dorado al enfocar. */
    static Drawable pestana(Context c, boolean activa) {
        Bitmap bmp = cargarBmp(c, activa ? "marco_pestana_activa" : "marco_pestana");
        if (bmp != null) return new ExtremosDrawable(c, bmp, 70, 0.230f, 0.268f);
        return fondo(c, activa ? Color.argb(235, 196, 44, 58) : Color.argb(140, 34, 40, 56), 10);
    }

    /** Barra metálica remachada para filas de opciones (halo dorado al enfocar). */
    static Drawable fila(Context c) {
        boolean ancha = !esPantallaCuadrada(c);
        Bitmap bmp = cargarBmp(c, ancha ? "marco_fila_169" : "marco_fila_43");
        if (bmp != null) {
            return new ExtremosDrawable(c, bmp, ancha ? 36 : 64,
                    ancha ? 0.152f : 0.115f, ancha ? 0.152f : 0.115f);
        }
        return fondo(c, Color.argb(145, 30, 36, 48), 10);
    }

    /** Barra ancha metálica para pies de ayuda o encabezados (halo dorado al enfocar). */
    static Drawable barra(Context c) {
        boolean ancha = !esPantallaCuadrada(c);
        Bitmap bmp = cargarBmp(c, ancha ? "marco_barra_169" : "marco_barra_43");
        if (bmp != null) return new ExtremosDrawable(c, bmp, ancha ? 48 : 72, 0.09f, 0.09f);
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

    /** Halo dorado transparente de dos capas para tarjetas redondeadas sin ExtremosDrawable (p. ej. Logros). */
    private static final class ContornoDoradoDrawable extends Drawable {
        private final float radius;
        private final float inset;
        private final Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        ContornoDoradoDrawable(Context c, float radioDp) {
            this.radius = dp(c, radioDp);
            this.inset = Math.max(1f, dp(c, 1.2f));
            outer.setStyle(Paint.Style.STROKE);
            outer.setStrokeWidth(dp(c, 4.0f));
            outer.setColor(Color.argb(105, 255, 192, 64));
            inner.setStyle(Paint.Style.STROKE);
            inner.setStrokeWidth(dp(c, 1.8f));
            inner.setColor(Color.rgb(255, 224, 128));
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            rf.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            if (rf.width() <= 0 || rf.height() <= 0) return;
            float r = Math.min(radius, Math.min(rf.width(), rf.height()) / 2f);
            canvas.drawRoundRect(rf, r, r, outer);
            canvas.drawRoundRect(rf, r, r, inner);
        }

        @Override public void setAlpha(int alpha) {
            outer.setAlpha(Math.round(105 * (alpha / 255f)));
            inner.setAlpha(alpha);
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter cf) {
            outer.setColorFilter(cf);
            inner.setColorFilter(cf);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Selección con mando: halo dorado ajustado exactamente al contorno de la tarjeta (sin cambiar el fondo). */
    static void aplicarFocoTarjeta(View v, boolean tiene, float radio) {
        if (v == null) return;
        Drawable bg = v.getBackground();
        if (bg instanceof ExtremosDrawable) {
            ((ExtremosDrawable) bg).setEnfocado(tiene);
            if (Build.VERSION.SDK_INT >= 23) {
                v.setForeground(null);
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            v.setForeground(tiene ? new ContornoDoradoDrawable(v.getContext(), radio) : null);
        }
        v.setAlpha(tiene ? 1f : 0.94f);
    }

    /** Selección con mando: halo dorado sobre el contorno al enfocar. */
    static void foco(View v, float radio) {
        foco(v, radio, null);
    }

    static void foco(View v, float radio, Runnable alEnfocar) {
        v.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) {
            v.setDefaultFocusHighlightEnabled(false);
        }
        v.setOnFocusChangeListener((view, tiene) -> {
            aplicarFocoTarjeta(view, tiene, radio);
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

    /** ¿Mostrar botón táctil de volver en menús? Activo sin mando físico o con táctil siempre visible. */
    static boolean mostrarVolverTactil(Context c) {
        return !hayMando() || Ajustes.touchMode(c) == 1;
    }

    /** Botón táctil compacto de volver (←) con placa metálica y flecha vectorial nítida. */
    static View botonVolver(Context c, Runnable alPulsar) {
        final Paint sombra = new Paint(Paint.ANTI_ALIAS_FLAG);
        sombra.setStyle(Paint.Style.STROKE);
        sombra.setStrokeCap(Paint.Cap.ROUND);
        sombra.setStrokeJoin(Paint.Join.ROUND);
        sombra.setStrokeWidth(dp(c, 2.3f));
        sombra.setColor(Color.argb(200, 0, 0, 0));

        final Paint trazo = new Paint(Paint.ANTI_ALIAS_FLAG);
        trazo.setStyle(Paint.Style.STROKE);
        trazo.setStrokeCap(Paint.Cap.ROUND);
        trazo.setStrokeJoin(Paint.Join.ROUND);
        trazo.setStrokeWidth(dp(c, 2.3f));
        trazo.setColor(TEXTO);

        final float offY = dp(c, 1);

        View btn = new View(c) {
            @Override
            public void setPressed(boolean pressed) {
                super.setPressed(pressed);
                setAlpha(pressed ? 0.68f : 1f);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth();
                float h = getHeight();
                if (w <= 0 || h <= 0) return;
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                float r = Math.min(w, h) * 0.24f;
                float head = r * 0.72f;

                // Sombra
                canvas.drawLine(cx + r, cy + offY, cx - r, cy + offY, sombra);
                canvas.drawLine(cx - r + head, cy - head + offY, cx - r, cy + offY, sombra);
                canvas.drawLine(cx - r, cy + offY, cx - r + head, cy + head + offY, sombra);

                // Flecha
                canvas.drawLine(cx + r, cy, cx - r, cy, trazo);
                canvas.drawLine(cx - r + head, cy - head, cx - r, cy, trazo);
                canvas.drawLine(cx - r, cy, cx - r + head, cy + head, trazo);
            }
        };
        btn.setBackground(pestana(c, false));
        btn.setClickable(true);
        btn.setFocusable(false);
        btn.setContentDescription("Volver");
        btn.setOnClickListener(v -> {
            if (alPulsar != null) alPulsar.run();
        });
        return btn;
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
