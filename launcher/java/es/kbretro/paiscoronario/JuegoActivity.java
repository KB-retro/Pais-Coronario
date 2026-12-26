package es.kbretro.paiscoronario;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.unity3d.player.UnityPlayer;
import com.unity3d.player.UnityPlayerActivity;

/** Activity del juego en proceso :juego con menú rápido al pulsar Back. */
public class JuegoActivity extends UnityPlayerActivity {
    private FrameLayout overlayMenu;
    private Button btnTouch;
    private Button btnAspect;
    private Button btnFps;
    private Button btnResume;
    private boolean menuAbierto = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Estilo.pantallaCompleta(this);
        construirMenuRapido();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Estilo.pantallaCompleta(this);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0) {
            toggleMenu();
            return true;
        }
        if (menuAbierto && event != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            int kc = event.getKeyCode();
            if (kc == KeyEvent.KEYCODE_BUTTON_B || kc == KeyEvent.KEYCODE_ESCAPE) {
                cerrarMenu();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void toggleMenu() {
        if (menuAbierto) {
            cerrarMenu();
        } else {
            abrirMenu();
        }
    }

    private void abrirMenu() {
        menuAbierto = true;
        actualizarEtiquetas();
        if (overlayMenu != null) {
            overlayMenu.setVisibility(View.VISIBLE);
            overlayMenu.bringToFront();
        }
        if (mUnityPlayer != null) {
            mUnityPlayer.pause();
        }
        if (btnResume != null) {
            btnResume.requestFocus();
        }
    }

    void cerrarMenu() {
        menuAbierto = false;
        if (overlayMenu != null) {
            overlayMenu.setVisibility(View.GONE);
        }
        if (mUnityPlayer != null) {
            mUnityPlayer.resume();
        }
        Estilo.pantallaCompleta(this);
    }

    void actualizarEtiquetas() {
        int touch = Ajustes.touchMode(this);
        String tStr = touch == 1 ? "Siempre" : (touch == 2 ? "Ocultos" : "Auto");
        if (btnTouch != null) btnTouch.setText("Controles táctiles: " + tStr);

        int asp = Ajustes.aspectMode(this);
        String aStr = asp == 1 ? "16:9" : (asp == 2 ? "4:3" : "Nativa");
        if (btnAspect != null) btnAspect.setText("Aspecto: " + aStr);

        int fps = Ajustes.targetFps(this);
        if (btnFps != null) btnFps.setText("FPS objetivo: " + fps + " Hz");
    }

    void notificarUnity() {
        try {
            UnityPlayer.UnitySendMessage("PaisCoronario_AndroidBootstrap", "ReloadLauncherPrefs", "");
        } catch (Throwable ignored) {}
    }

    private void construirMenuRapido() {
        overlayMenu = new FrameLayout(this);
        overlayMenu.setBackgroundColor(Color.argb(190, 6, 8, 14));
        overlayMenu.setVisibility(View.GONE);
        overlayMenu.setClickable(true);
        overlayMenu.setFocusable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 20);
        card.setPadding(p, p, p, p);

        TextView titulo = Estilo.texto(this, "MENÚ RÁPIDO · CROW COUNTRY", 18, Estilo.AMBAR, true);
        titulo.setGravity(Gravity.CENTER);
        card.addView(titulo);

        View sep = new View(this);
        sep.setBackgroundColor(Color.argb(90, 240, 168, 64));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Estilo.dp(this, 1));
        sp.topMargin = Estilo.dp(this, 8);
        sp.bottomMargin = Estilo.dp(this, 12);
        card.addView(sep, sp);

        btnResume = Estilo.boton(this, "Reanudar partida", true);
        btnResume.setOnClickListener(new AccionClick(this, 0));
        card.addView(btnResume, lpBtn());

        btnTouch = Estilo.boton(this, "Controles táctiles: Auto", false);
        btnTouch.setOnClickListener(new AccionClick(this, 1));
        card.addView(btnTouch, lpBtn());

        btnAspect = Estilo.boton(this, "Aspecto: Nativa", false);
        btnAspect.setOnClickListener(new AccionClick(this, 2));
        card.addView(btnAspect, lpBtn());

        btnFps = Estilo.boton(this, "FPS objetivo: 60 Hz", false);
        btnFps.setOnClickListener(new AccionClick(this, 3));
        card.addView(btnFps, lpBtn());

        Button btnLauncher = Estilo.boton(this, "Volver al Launcher", false);
        btnLauncher.setOnClickListener(new AccionClick(this, 4));
        card.addView(btnLauncher, lpBtn());

        Button btnSalir = Estilo.boton(this, "Salir del juego", false);
        btnSalir.setOnClickListener(new AccionClick(this, 5));
        card.addView(btnSalir, lpBtn());

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Estilo.dp(this, 360), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlayMenu.addView(card, clp);
        addContentView(overlayMenu, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        actualizarEtiquetas();
    }

    private LinearLayout.LayoutParams lpBtn() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Estilo.dp(this, 8);
        return lp;
    }

    void ejecutarAccion(int id) {
        if (id == 0) {
            cerrarMenu();
        } else if (id == 1) {
            int next = (Ajustes.touchMode(this) + 1) % 3;
            Ajustes.setTouchMode(this, next);
            actualizarEtiquetas();
            notificarUnity();
        } else if (id == 2) {
            int next = (Ajustes.aspectMode(this) + 1) % 3;
            Ajustes.setAspectMode(this, next);
            actualizarEtiquetas();
            notificarUnity();
        } else if (id == 3) {
            int cur = Ajustes.targetFps(this);
            int next = cur == 60 ? 120 : (cur == 120 ? 30 : 60);
            Ajustes.setTargetFps(this, next);
            actualizarEtiquetas();
            notificarUnity();
        } else if (id == 4) {
            Intent i = new Intent(this, LanzadorActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
            finish();
        } else if (id == 5) {
            finishAffinity();
            System.exit(0);
        }
    }

    private static final class AccionClick implements View.OnClickListener {
        private final JuegoActivity act;
        private final int id;

        AccionClick(JuegoActivity act, int id) {
            this.act = act;
            this.id = id;
        }

        @Override
        public void onClick(View v) {
            act.ejecutarAccion(id);
        }
    }
}
