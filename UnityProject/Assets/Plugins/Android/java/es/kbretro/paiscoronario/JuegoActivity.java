package es.kbretro.paiscoronario;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.unity3d.player.UnityPlayer;
import com.unity3d.player.UnityPlayerActivity;

/** Activity del juego en proceso :juego con puente de mando físico JNI para Rewired,
 *  notificaciones de logros de Steam y menú rápido navegable con mando y táctil al pulsar Back. */
public class JuegoActivity extends UnityPlayerActivity {
    // Estado del mando físico leído desde Unity (CrowCountryTouchControls.cs) vía JNI.
    // Bits: 0=A, 1=B, 2=X, 3=Y, 4=L1, 5=R1, 6=L2, 7=R2,
    //       8=START, 9=SELECT, 10=L3, 11=R3, 12=DPAD_UP, 13=DPAD_DOWN, 14=DPAD_LEFT, 15=DPAD_RIGHT
    public static volatile int padButtons = 0;
    public static volatile float padLX = 0f;
    public static volatile float padLY = 0f;
    public static volatile float padRX = 0f;
    public static volatile float padRY = 0f;
    public static volatile float padHatX = 0f;
    public static volatile float padHatY = 0f;
    public static volatile float padL2 = 0f;
    public static volatile float padR2 = 0f;
    public static volatile boolean padActivo = false;

    private static final int BIT_A = 1 << 0;
    private static final int BIT_B = 1 << 1;
    private static final int BIT_X = 1 << 2;
    private static final int BIT_Y = 1 << 3;
    private static final int BIT_L1 = 1 << 4;
    private static final int BIT_R1 = 1 << 5;
    private static final int BIT_L2 = 1 << 6;
    private static final int BIT_R2 = 1 << 7;
    private static final int BIT_START = 1 << 8;
    private static final int BIT_SELECT = 1 << 9;
    private static final int BIT_L3 = 1 << 10;
    private static final int BIT_R3 = 1 << 11;
    private static final int BIT_DPAD_UP = 1 << 12;
    private static final int BIT_DPAD_DOWN = 1 << 13;
    private static final int BIT_DPAD_LEFT = 1 << 14;
    private static final int BIT_DPAD_RIGHT = 1 << 15;

    private static final String[] UPSCALER_NOMBRES = { "Off", "FXAA", "AMD CAS", "AMD FSR 1.0", "FXAA + FSR 1.0" };
    private static final String[] FILTRO_NOMBRES = {
        "Original", "PSX Retro", "CRT Trinitron", "VHS 1990",
        "Cine Survival", "Noir", "Visión Nocturna", "Colores Vivos"
    };
    private static final String[] VEL_NOMBRES = { "0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x" };

    private FrameLayout overlayMenu;
    private ScrollView scrollMenu;
    private Button btnResume;
    private Button btnTouch;
    private Button btnAspect;
    private Button btnFps;
    private Button btnUpscaler;
    private Button btnFiltro;
    private Button btnVelocidad;
    private Button btnGod;
    private Button btnAmmo;
    private Button btnLogros;
    private Button[] menuBotones;
    private int menuIndice = 0;
    private long ultimoMovStickMs = 0L;
    private boolean menuAbierto = false;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private static void resetPadState() {
        padButtons = 0;
        padLX = 0f;
        padLY = 0f;
        padRX = 0f;
        padRY = 0f;
        padHatX = 0f;
        padHatY = 0f;
        padL2 = 0f;
        padR2 = 0f;
    }

    private static int bitParaTecla(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A: return BIT_A;
            case KeyEvent.KEYCODE_BUTTON_B: return BIT_B;
            case KeyEvent.KEYCODE_BUTTON_X: return BIT_X;
            case KeyEvent.KEYCODE_BUTTON_Y: return BIT_Y;
            case KeyEvent.KEYCODE_BUTTON_L1: return BIT_L1;
            case KeyEvent.KEYCODE_BUTTON_R1: return BIT_R1;
            case KeyEvent.KEYCODE_BUTTON_L2: return BIT_L2;
            case KeyEvent.KEYCODE_BUTTON_R2: return BIT_R2;
            case KeyEvent.KEYCODE_BUTTON_START: return BIT_START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return BIT_SELECT;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return BIT_L3;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return BIT_R3;
            case KeyEvent.KEYCODE_DPAD_UP: return BIT_DPAD_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return BIT_DPAD_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return BIT_DPAD_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return BIT_DPAD_RIGHT;
            default: return 0;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resetPadState();
        Estilo.pantallaCompleta(this);
        construirMenuRapido();
        Logros.oyente = id -> runOnUiThread(() -> mostrarLogro(id));
    }

    @Override
    protected void onDestroy() {
        Logros.oyente = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        resetPadState();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Estilo.pantallaCompleta(this);
        }
    }

    public void abrirLogrosDesdeUnity() {
        runOnUiThread(() -> Logros.mostrarDialogo(this, () -> Estilo.pantallaCompleta(this)));
    }

    private void mostrarLogro(String id) {
        Logros.Logro l = Logros.buscar(id);
        String titulo = l != null ? l.titulo : id;

        LinearLayout toast = new LinearLayout(this);
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        toast.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 10);
        toast.setPadding(p + 4, p, p + 6, p);

        TextView icono = Estilo.texto(this, "🏆", 22, Estilo.AMBAR, true);
        icono.setPadding(0, 0, Estilo.dp(this, 10), 0);
        toast.addView(icono);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Estilo.texto(this, "Logro desbloqueado", 11, Estilo.CIAN, true));
        col.addView(Estilo.texto(this, titulo, 14, Estilo.TEXTO, true));
        toast.addView(col);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Estilo.dp(this, 16);

        ViewGroup root = (ViewGroup) getWindow().getDecorView();
        root.addView(toast, lp);
        toast.setAlpha(0f);
        toast.setTranslationY(-Estilo.dp(this, 24));
        toast.animate().alpha(1f).translationY(0f).setDuration(260).start();
        uiHandler.postDelayed(() -> toast.animate()
                .alpha(0f)
                .translationY(-Estilo.dp(this, 24))
                .setDuration(260)
                .withEndAction(() -> root.removeView(toast))
                .start(), 4200);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event == null) {
            return super.dispatchKeyEvent(null);
        }
        int kc = event.getKeyCode();
        int action = event.getAction();

        if (kc == KeyEvent.KEYCODE_BACK) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                toggleMenu();
            }
            return true;
        }

        if (menuAbierto) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_W) {
                    moverSeleccionMenu(-1);
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_DOWN || kc == KeyEvent.KEYCODE_S) {
                    moverSeleccionMenu(1);
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_A) {
                    if (menuIndice >= 1 && menuIndice <= 8) {
                        ciclarOpcionMenu(menuIndice, -1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_RIGHT || kc == KeyEvent.KEYCODE_D) {
                    if (menuIndice >= 1 && menuIndice <= 8) {
                        ciclarOpcionMenu(menuIndice, 1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_A
                        || kc == KeyEvent.KEYCODE_DPAD_CENTER
                        || kc == KeyEvent.KEYCODE_ENTER
                        || kc == KeyEvent.KEYCODE_NUMPAD_ENTER
                        || kc == KeyEvent.KEYCODE_SPACE) {
                    ejecutarAccion(menuIndice);
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_B || kc == KeyEvent.KEYCODE_ESCAPE) {
                    cerrarMenu();
                    return true;
                }
            }
            return true;
        }

        int bit = bitParaTecla(kc);
        if (bit != 0) {
            if (action == KeyEvent.ACTION_DOWN) {
                padButtons |= bit;
                padActivo = true;
            } else if (action == KeyEvent.ACTION_UP) {
                padButtons &= ~bit;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event == null) {
            return super.dispatchGenericMotionEvent(null);
        }
        int src = event.getSource();
        boolean esMando = (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD;

        if (menuAbierto) {
            if (esMando) {
                float y = event.getAxisValue(MotionEvent.AXIS_Y);
                float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                float v = Math.abs(hatY) > Math.abs(y) ? hatY : y;
                long now = SystemClock.uptimeMillis();
                if (Math.abs(v) > 0.55f && now - ultimoMovStickMs >= 200L) {
                    ultimoMovStickMs = now;
                    moverSeleccionMenu(v > 0f ? 1 : -1);
                } else if (Math.abs(v) < 0.25f) {
                    ultimoMovStickMs = 0L;
                }
            }
            return true;
        }

        if (esMando) {
            float lx = event.getAxisValue(MotionEvent.AXIS_X);
            float ly = event.getAxisValue(MotionEvent.AXIS_Y);
            float rx = event.getAxisValue(MotionEvent.AXIS_Z);
            float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            float l2 = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
            float r2 = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
            padLX = lx;
            padLY = ly;
            padRX = rx;
            padRY = ry;
            padHatX = hx;
            padHatY = hy;
            padL2 = l2;
            padR2 = r2;
            if (Math.abs(lx) > 0.15f || Math.abs(ly) > 0.15f
                    || Math.abs(rx) > 0.15f || Math.abs(ry) > 0.15f
                    || Math.abs(hx) > 0.15f || Math.abs(hy) > 0.15f
                    || l2 > 0.15f || r2 > 0.15f) {
                padActivo = true;
            }
        }
        return super.dispatchGenericMotionEvent(event);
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
        menuIndice = 0;
        ultimoMovStickMs = 0L;
        resetPadState();
        actualizarEtiquetas();
        if (overlayMenu != null) {
            overlayMenu.setVisibility(View.VISIBLE);
            overlayMenu.bringToFront();
        }
        if (mUnityPlayer != null) {
            mUnityPlayer.pause();
        }
        actualizarFocoMenu();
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

    private void moverSeleccionMenu(int delta) {
        if (menuBotones == null || menuBotones.length == 0) return;
        menuIndice = (menuIndice + delta + menuBotones.length) % menuBotones.length;
        actualizarFocoMenu();
    }

    private void actualizarFocoMenu() {
        if (menuBotones == null) return;
        for (int i = 0; i < menuBotones.length; i++) {
            Button b = menuBotones[i];
            if (b == null) continue;
            boolean sel = (i == menuIndice);
            GradientDrawable bg;
            if (i == 0) {
                bg = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[] { Estilo.CARMESI, Estilo.AMBAR });
                bg.setCornerRadius(Estilo.dp(this, 14));
            } else {
                bg = Estilo.fondo(this, sel ? Color.rgb(52, 60, 82) : Estilo.CONTROL, 14);
            }
            if (sel) {
                bg.setStroke(Estilo.dp(this, 3), Estilo.AMBAR);
            }
            b.setBackground(bg);
            b.setForeground(null);
            b.animate().scaleX(sel ? 1.03f : 1f).scaleY(sel ? 1.03f : 1f).setDuration(90).start();
            if (sel) {
                b.requestFocus();
                if (scrollMenu != null) {
                    final View fv = b;
                    scrollMenu.post(() -> scrollMenu.smoothScrollTo(0, Math.max(0, fv.getTop() - Estilo.dp(this, 24))));
                }
            }
        }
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

        int up = Math.max(0, Math.min(UPSCALER_NOMBRES.length - 1, Ajustes.upscaler(this)));
        if (btnUpscaler != null) btnUpscaler.setText("FSR / FXAA: " + UPSCALER_NOMBRES[up]);

        int flt = Math.max(0, Math.min(FILTRO_NOMBRES.length - 1, Ajustes.visualFilter(this)));
        if (btnFiltro != null) btnFiltro.setText("Filtro visual: " + FILTRO_NOMBRES[flt]);

        int spd = Math.max(0, Math.min(VEL_NOMBRES.length - 1, Ajustes.cheatSpeed(this)));
        if (btnVelocidad != null) btnVelocidad.setText("Velocidad: " + VEL_NOMBRES[spd]);

        if (btnGod != null) btnGod.setText("Modo Dios: " + (Ajustes.cheatGod(this) ? "Sí" : "No"));
        if (btnAmmo != null) btnAmmo.setText("Munición inf.: " + (Ajustes.cheatAmmo(this) ? "Sí" : "No"));

        if (btnLogros != null) {
            int n = Logros.desbloqueados(this).size();
            btnLogros.setText("🏆 Logros de Steam (" + n + " / " + Logros.TODOS.length + ")");
        }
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
        overlayMenu.setFocusable(false);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 16);
        card.setPadding(p, p, p, p);

        TextView titulo = Estilo.texto(this, "MENÚ RÁPIDO · CROW COUNTRY", 17, Estilo.AMBAR, true);
        titulo.setGravity(Gravity.CENTER);
        card.addView(titulo);

        View sep = new View(this);
        sep.setBackgroundColor(Color.argb(90, 240, 168, 64));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Estilo.dp(this, 1));
        sp.topMargin = Estilo.dp(this, 6);
        sp.bottomMargin = Estilo.dp(this, 8);
        card.addView(sep, sp);

        scrollMenu = new ScrollView(this);
        scrollMenu.setFocusable(false);
        LinearLayout lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(Estilo.dp(this, 4), 0, Estilo.dp(this, 4), Estilo.dp(this, 4));
        scrollMenu.addView(lista);
        card.addView(scrollMenu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        btnResume = Estilo.boton(this, "Reanudar partida", true);
        btnTouch = Estilo.boton(this, "Controles táctiles: Auto", false);
        btnAspect = Estilo.boton(this, "Aspecto: Nativa", false);
        btnFps = Estilo.boton(this, "FPS objetivo: 60 Hz", false);
        btnUpscaler = Estilo.boton(this, "FSR / FXAA: Off", false);
        btnFiltro = Estilo.boton(this, "Filtro visual: Original", false);
        btnVelocidad = Estilo.boton(this, "Velocidad: 1x", false);
        btnGod = Estilo.boton(this, "Modo Dios: No", false);
        btnAmmo = Estilo.boton(this, "Munición inf.: No", false);
        btnLogros = Estilo.boton(this, "🏆 Logros de Steam", false);
        Button btnLauncher = Estilo.boton(this, "Volver al Launcher", false);
        Button btnSalir = Estilo.boton(this, "Salir del juego", false);

        menuBotones = new Button[] {
            btnResume, btnTouch, btnAspect, btnFps,
            btnUpscaler, btnFiltro, btnVelocidad, btnGod, btnAmmo,
            btnLogros, btnLauncher, btnSalir
        };
        for (int i = 0; i < menuBotones.length; i++) {
            Button b = menuBotones[i];
            b.setFocusable(true);
            b.setFocusableInTouchMode(true);
            b.setOnFocusChangeListener(null);
            b.setOnClickListener(new AccionClick(this, i));
            lista.addView(b, lpBtn());
        }

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Estilo.dp(this, 390), Estilo.dp(this, 380), Gravity.CENTER);
        overlayMenu.addView(card, clp);
        addContentView(overlayMenu, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        actualizarEtiquetas();
        actualizarFocoMenu();
    }

    private LinearLayout.LayoutParams lpBtn() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Estilo.dp(this, 6);
        return lp;
    }

    private void ciclarOpcionMenu(int id, int dir) {
        if (id == 1) {
            int next = (Ajustes.touchMode(this) + dir + 3) % 3;
            Ajustes.setTouchMode(this, next);
        } else if (id == 2) {
            int next = (Ajustes.aspectMode(this) + dir + 3) % 3;
            Ajustes.setAspectMode(this, next);
        } else if (id == 3) {
            int[] vals = { 30, 60, 120 };
            int cur = Ajustes.targetFps(this);
            int idx = cur == 30 ? 0 : (cur == 120 ? 2 : 1);
            int next = vals[(idx + dir + vals.length) % vals.length];
            Ajustes.setTargetFps(this, next);
        } else if (id == 4) {
            int next = (Ajustes.upscaler(this) + dir + UPSCALER_NOMBRES.length) % UPSCALER_NOMBRES.length;
            Ajustes.setUpscaler(this, next);
        } else if (id == 5) {
            int next = (Ajustes.visualFilter(this) + dir + FILTRO_NOMBRES.length) % FILTRO_NOMBRES.length;
            Ajustes.setVisualFilter(this, next);
        } else if (id == 6) {
            int next = (Ajustes.cheatSpeed(this) + dir + VEL_NOMBRES.length) % VEL_NOMBRES.length;
            Ajustes.setCheatSpeed(this, next);
        } else if (id == 7) {
            Ajustes.setCheatGod(this, !Ajustes.cheatGod(this));
        } else if (id == 8) {
            Ajustes.setCheatAmmo(this, !Ajustes.cheatAmmo(this));
        }
        actualizarEtiquetas();
        notificarUnity();
    }

    void ejecutarAccion(int id) {
        menuIndice = id;
        if (id == 0) {
            cerrarMenu();
        } else if (id >= 1 && id <= 8) {
            ciclarOpcionMenu(id, 1);
        } else if (id == 9) {
            Logros.mostrarDialogo(this, () -> Estilo.pantallaCompleta(this));
        } else if (id == 10) {
            Intent i = new Intent(this, LanzadorActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
            finish();
        } else if (id == 11) {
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
