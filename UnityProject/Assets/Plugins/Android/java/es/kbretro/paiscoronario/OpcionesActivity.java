package es.kbretro.paiscoronario;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Opciones del lanzador: Controles táctiles, FPS y Aspect Ratio (16:9 / 4:3 automático). */
public final class OpcionesActivity extends Activity {
    private Button btnTouch, btnFps, btnAspect, btnMusica;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setGravity(Gravity.CENTER);
        raiz.setBackgroundColor(Estilo.FONDO);
        raiz.setPadding(Estilo.dp(this, 24), Estilo.dp(this, 24), Estilo.dp(this, 24), Estilo.dp(this, 24));

        TextView titulo = Estilo.texto(this, "OPCIONES", 22, Estilo.AMBAR, true);
        titulo.setPadding(0, 0, 0, Estilo.dp(this, 16));
        raiz.addView(titulo);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(this));
        panel.setPadding(Estilo.dp(this, 18), Estilo.dp(this, 16), Estilo.dp(this, 18), Estilo.dp(this, 16));

        btnTouch = Estilo.boton(this, "", false);
        btnTouch.setOnClickListener(v -> {
            Ajustes.setTouchMode(this, (Ajustes.touchMode(this) + 1) % 3);
            refrescar();
        });
        panel.addView(btnTouch, lp());

        btnFps = Estilo.boton(this, "", false);
        btnFps.setOnClickListener(v -> {
            int cur = Ajustes.targetFps(this);
            int next = (cur == 30) ? 60 : (cur == 60 ? 120 : 30);
            Ajustes.setTargetFps(this, next);
            refrescar();
        });
        panel.addView(btnFps, lp());

        btnAspect = Estilo.boton(this, "", false);
        btnAspect.setOnClickListener(v -> {
            Ajustes.setAspectMode(this, (Ajustes.aspectMode(this) + 1) % 3);
            refrescar();
        });
        panel.addView(btnAspect, lp());

        btnMusica = Estilo.boton(this, "", false);
        btnMusica.setOnClickListener(v -> {
            Ajustes.setMusicaLanzador(this, !Ajustes.musicaLanzador(this));
            MusicaLanzador.actualizar(this);
            refrescar();
        });
        panel.addView(btnMusica, lp());

        Button volver = Estilo.boton(this, "Volver", true);
        volver.setOnClickListener(v -> finish());
        panel.addView(volver, new LinearLayout.LayoutParams(Estilo.dp(this, 320), -2));

        raiz.addView(panel);
        setContentView(raiz);
        refrescar();
        btnTouch.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicaLanzador.entrar(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        MusicaLanzador.salir();
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Estilo.dp(this, 320), -2);
        p.bottomMargin = Estilo.dp(this, 10);
        return p;
    }

    private void refrescar() {
        String[] modosTouch = { "Automático (mando/táctil)", "Siempre visibles", "Desactivados" };
        btnTouch.setText("Controles táctiles: " + modosTouch[Ajustes.touchMode(this) % 3]);

        btnFps.setText("Frecuencia objetivo: " + Ajustes.targetFps(this) + " FPS");

        String[] modosAspect = { "Automático (16:9 / 4:3 nativo)", "Forzar 16:9", "Forzar 4:3" };
        btnAspect.setText("Relación de aspecto: " + modosAspect[Ajustes.aspectMode(this) % 3]);

        btnMusica.setText("Música del lanzador: " + (Ajustes.musicaLanzador(this) ? "Sí" : "No"));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
