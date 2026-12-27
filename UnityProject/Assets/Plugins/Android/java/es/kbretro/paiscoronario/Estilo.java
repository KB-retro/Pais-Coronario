package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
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

    /** Placa metálica para pestañas (roja activa / gris inactiva). */
    static Drawable pestana(Context c, boolean activa) {
        Bitmap bmp = cargarBmp(c, activa ? "marco_pestana_activa" : "marco_pestana");
        if (bmp != null) {
            return new NineSliceDrawable(bmp, 58, 24, 58, 24, dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8));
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
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, principal ? 16 : 14);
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
        foco(b, 8);
        return b;
    }

    /** Selección con mando: borde brillante ámbar encima de la vista (API 23+). */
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
            view.setForeground(tiene ? borde : null);
            view.animate().scaleX(tiene ? 1.02f : 1f).scaleY(tiene ? 1.02f : 1f).setDuration(110).start();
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
