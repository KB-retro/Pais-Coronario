package es.kbretro.paiscoronario;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** Pantalla de logros de Steam de Crow Country desde el lanzador. */
public final class LogrosActivity extends Activity {
    private View btnVolver;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);

        ImageView fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = Estilo.fondoPantalla(this);
        if (bgId != 0) fondo.setImageResource(bgId);
        fondo.setAlpha(0.35f);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = Logros.construirPanel(this, false, this::finish);
        btnVolver = panel.findViewById(Logros.ID_BTN_VOLVER);
        int[] sz = Estilo.tamanoPanel(this, false);
        FrameLayout.LayoutParams lpRaiz = new FrameLayout.LayoutParams(sz[0], sz[1], android.view.Gravity.CENTER);
        raiz.addView(panel, lpRaiz);

        setContentView(raiz);
        Estilo.pantallaCompleta(this);

        Object tag = panel.getTag();
        if (tag instanceof LinearLayout && ((LinearLayout) tag).getChildCount() > 0) {
            ((LinearLayout) tag).getChildAt(0).requestFocus();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if ((e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B || e.getKeyCode() == KeyEvent.KEYCODE_ESCAPE)
                && e.getAction() == KeyEvent.ACTION_UP) {
            finish();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onStart() {
        super.onStart();
        MusicaLanzador.entrar(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (btnVolver != null) {
            btnVolver.setVisibility(Estilo.mostrarVolverTactil(this) ? View.VISIBLE : View.GONE);
        }
        MusicaLanzador.asegurar(this);
    }

    @Override
    protected void onStop() {
        MusicaLanzador.salir(this);
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean tiene) {
        super.onWindowFocusChanged(tiene);
        if (tiene) Estilo.pantallaCompleta(this);
    }
}
