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
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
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
    static final int CIAN    = Color.rgb(255, 214, 118); // acento cálido ámbar brillante para foco
    static final int TEXTO   = Color.rgb(244, 240, 230);
    static final int TENUE   = Color.rgb(176, 178, 184);

    static final int FORMA_FILA    = 0;
    static final int FORMA_PESTANA = 1;
    static final int FORMA_PANEL   = 2;

    private static final Map<String, Bitmap> CACHE_BMP = new HashMap<>();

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

    /** Borde luminoso de foco que sigue exactamente la silueta biselada/octagonal de cada placa 9-slice. */
    static final class FormaFocoDrawable extends Drawable {
        private final int forma;
        private final int sL, sT, dL, dT;
        private final float chSrcX, chSrcY;
        private final float strokeMain, strokeGlow, inset;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint  = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        FormaFocoDrawable(Context c, int forma) {
            this.forma = forma;
            if (forma == FORMA_PESTANA) {
                // marco_pestana: 355x110, bisel (32,0)->(1,36), 9-slice sL=42,sT=38 -> dL=18dp,dT=14dp
                this.sL = 42; this.sT = 38;
                this.chSrcX = 32f; this.chSrcY = 36f;
                this.dL = dp(c, 18); this.dT = dp(c, 14);
            } else if (forma == FORMA_PANEL) {
                // marco_panel: 720x575, bisel (48,0)->(3,48), 9-slice sL=88,sT=84 -> dL=32dp,dT=30dp
                this.sL = 88; this.sT = 84;
                this.chSrcX = 48f; this.chSrcY = 48f;
                this.dL = dp(c, 32); this.dT = dp(c, 30);
            } else {
                // marco_fila: 640x67, bisel (10,0)->(0,10), 9-slice sL=48,sT=16 -> dL=20dp,dT=8dp
                this.sL = 48; this.sT = 16;
                this.chSrcX = 10f; this.chSrcY = 10f;
                this.dL = dp(c, 20); this.dT = dp(c, 8);
            }
            this.strokeMain = dp(c, 2.2f);
            this.strokeGlow = dp(c, 5.2f);
            this.inset = dp(c, 1.0f);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.argb(30, 255, 206, 102));

            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeWidth(strokeGlow);
            glowPaint.setStrokeJoin(Paint.Join.ROUND);
            glowPaint.setColor(Color.argb(115, 255, 178, 52));

            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeMain);
            rimPaint.setStrokeJoin(Paint.Join.ROUND);
            rimPaint.setColor(CIAN);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width();
            float h = b.height();
            float dl = Math.min(dL, w * 0.5f);
            float dt = Math.min(dT, h * 0.5f);
            float cx = dl * (chSrcX / sL);
            float cy = dt * (chSrcY / sT);
            if (forma == FORMA_PESTANA) {
                cy = Math.min(cy, h * 0.44f);
                cx = Math.min(cx, w * 0.28f);
            } else {
                cx = Math.min(cx, w * 0.25f);
                cy = Math.min(cy, h * 0.42f);
            }

            float l = b.left + inset;
            float t = b.top + inset;
            float r = b.right - inset;
            float bt = b.bottom - inset;

            path.reset();
            path.moveTo(l + cx, t);
            path.lineTo(r - cx, t);
            path.lineTo(r, t + cy);
            path.lineTo(r, bt - cy);
            path.lineTo(r - cx, bt);
            path.lineTo(l + cx, bt);
            path.lineTo(l, bt - cy);
            path.lineTo(l, t + cy);
            path.close();

            canvas.drawPath(path, fillPaint);
            canvas.drawPath(path, glowPaint);
            canvas.drawPath(path, rimPaint);
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(Math.round(30 * (alpha / 255f)));
            glowPaint.setAlpha(Math.round(115 * (alpha / 255f)));
            rimPaint.setAlpha(alpha);
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter cf) {
            rimPaint.setColorFilter(cf);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Halo radial cálido detrás del icono seleccionado en el lanzador. */
    static final class HaloIconoDrawable extends Drawable {
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastW = -1, lastH = -1;

        HaloIconoDrawable(Context c) {
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(dp(c, 2.2f));
            ring.setColor(Color.argb(190, 255, 214, 118));
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            int w = b.width(), h = b.height();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = Math.min(w, h) * 0.50f;
            if (w != lastW || h != lastH) {
                lastW = w; lastH = h;
                glow.setShader(new RadialGradient(
                        cx, cy, Math.max(1f, radius),
                        new int[] {
                            Color.argb(165, 255, 206, 102),
                            Color.argb(105, 232, 92, 48),
                            Color.argb(42, 196, 44, 58),
                            Color.argb(0, 196, 44, 58)
                        },
                        new float[] { 0f, 0.45f, 0.78f, 1f },
                        Shader.TileMode.CLAMP));
            }
            canvas.drawCircle(cx, cy, radius, glow);
            canvas.drawCircle(cx, cy, radius * 0.78f, ring);
        }

        @Override public void setAlpha(int alpha) {
            glow.setAlpha(alpha);
            ring.setAlpha(Math.round(190 * (alpha / 255f)));
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter cf) {
            glow.setColorFilter(cf);
            ring.setColorFilter(cf);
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
                // Coordenadas relativas al contenido completo (sumando scrollY actual).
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

    /** Panel principal metálico remachado (fallback a borde ámbar si falta el recurso). */
    static Drawable panel(Context c) {
        Bitmap bmp = cargarBmp(c, "marco_panel");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 88, 84, 88, 84, dp(c, 32), dp(c, 30), dp(c, 32), dp(c, 30));
        }
        GradientDrawable g = fondo(c, PANEL, 18);
        g.setStroke(dp(c, 2), Color.argb(200, 240, 168, 64));
        return g;
    }

    /** Placa metálica para pestañas y botones (roja activa / gris inactiva). */
    static Drawable pestana(Context c, boolean activa) {
        Bitmap bmp = cargarBmp(c, activa ? "marco_pestana_activa" : "marco_pestana");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 42, 38, 42, 38, dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        }
        return fondo(c, activa ? Color.argb(190, 176, 36, 44) : Color.argb(140, 34, 40, 56), 10);
    }

    /** Barra metálica remachada con brillo ámbar para filas de opciones. */
    static Drawable fila(Context c) {
        Bitmap bmp = cargarBmp(c, "marco_fila");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 48, 16, 48, 16, dp(c, 20), dp(c, 8), dp(c, 20), dp(c, 8));
        }
        return fondo(c, Color.argb(145, 30, 36, 48), 10);
    }

    /** Barra ancha metálica para pies de ayuda o encabezados. */
    static Drawable barra(Context c) {
        Bitmap bmp = cargarBmp(c, "marco_barra");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 56, 22, 56, 22, dp(c, 22), dp(c, 8), dp(c, 22), dp(c, 8));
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
        focoForma(b, FORMA_PESTANA, null);
        return b;
    }

    /** Selección con mando que sigue la silueta exacta de la tarjeta (fila / pestaña / panel). */
    static void focoForma(View v, int forma, Runnable alEnfocar) {
        Context c = v.getContext();
        v.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) {
            v.setDefaultFocusHighlightEnabled(false);
        }
        final Drawable borde = new FormaFocoDrawable(c, forma);
        v.setOnFocusChangeListener((view, tiene) -> {
            if (Build.VERSION.SDK_INT >= 23) {
                view.setForeground(tiene ? borde : null);
            }
            view.setAlpha(tiene ? 1f : 0.92f);
            if (tiene && alEnfocar != null) {
                alEnfocar.run();
            }
        });
    }

    /** Selección con mando: borde brillante ámbar redondeado (para tarjetas redondeadas como Logros). */
    static void foco(View v, float radio) {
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
            view.setAlpha(tiene ? 1f : 0.92f);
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
