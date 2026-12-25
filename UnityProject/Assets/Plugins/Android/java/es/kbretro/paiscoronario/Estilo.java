package es.kbretro.paiscoronario;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Estilo visual del lanzador de País Coronario, basado en Ferrari-Chic (OutRun)
 *  adaptado a paleta survival-horror PSX (noche profunda, ámbar, carmesí y cian). */
final class Estilo {
    private Estilo() {}

    static final int FONDO   = Color.rgb(10, 12, 18);
    static final int PANEL   = Color.argb(230, 18, 22, 32);
    static final int CONTROL = Color.rgb(34, 40, 58);
    static final int CARMESI = Color.rgb(204, 48, 64);
    static final int AMBAR   = Color.rgb(240, 168, 64);
    static final int CIAN    = Color.rgb(80, 210, 240);
    static final int TEXTO   = Color.rgb(244, 242, 236);
    static final int TENUE   = Color.rgb(164, 170, 186);

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable fondo(Context c, int color, float radio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radio));
        return g;
    }

    static GradientDrawable panel(Context c) {
        GradientDrawable g = fondo(c, PANEL, 16);
        g.setStroke(dp(c, 2), Color.argb(200, 240, 168, 64));
        return g;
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
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, principal ? 18 : 15);
        b.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        b.setTextColor(TEXTO);
        if (principal) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] { CARMESI, AMBAR });
            g.setCornerRadius(dp(c, 12));
            b.setBackground(g);
        } else {
            b.setBackground(fondo(c, CONTROL, 12));
        }
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));
        b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
        foco(b, 12);
        return b;
    }

    static void foco(final View v, float radio) {
        Context c = v.getContext();
        v.setFocusable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            v.setDefaultFocusHighlightEnabled(false);
        }
        final GradientDrawable borde = new GradientDrawable();
        borde.setColor(Color.TRANSPARENT);
        borde.setCornerRadius(dp(c, radio));
        borde.setStroke(dp(c, 2.5f), CIAN);
        borde.setAlpha(0);
        if (v.getBackground() != null) {
            v.setBackground(new LayerDrawable(new android.graphics.drawable.Drawable[] { v.getBackground(), borde }));
        }
        v.setOnFocusChangeListener((view, hasFocus) -> {
            if (view.getBackground() instanceof LayerDrawable) {
                LayerDrawable ld = (LayerDrawable) view.getBackground();
                if (ld.getNumberOfLayers() > 1) {
                    ld.getDrawable(1).setAlpha(hasFocus ? 255 : 0);
                }
            }
            view.setScaleX(hasFocus ? 1.04f : 1.0f);
            view.setScaleY(hasFocus ? 1.04f : 1.0f);
        });
    }
}
