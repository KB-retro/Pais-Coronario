package es.kbretro.paiscoronario;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.unity3d.player.UnityPlayer;
import com.unity3d.player.UnityPlayerActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Activity del juego en proceso :juego con puente de mando físico JNI para Rewired,
 *  notificaciones de logros de Steam y menú rápido por secciones (estilo Ferrari-Chic). */
public class JuegoActivity extends UnityPlayerActivity {
    private static final int REQ_EDIT_TOUCH = 2001;
    public static volatile boolean inicioRapido = false;

    /** Consume la bandera de Inicio rápido lanzada desde el lanzador para saltar al último guardado. */
    public static boolean consumirInicioRapido() {
        boolean v = inicioRapido;
        inicioRapido = false;
        return v;
    }

    /** Muestra un aviso breve flotante en la parte superior desde Unity (p. ej. partida guardada/cargada). */
    public static void mostrarAvisoEnJuego(String msg) {
        JuegoActivity act = instancia;
        if (act == null || msg == null || msg.isEmpty()) return;
        act.runOnUiThread(() -> act.mostrarToastJuego(msg));
    }

    // Estado del mando físico leído desde Unity (CrowCountryTouchControls.cs) vía JNI.
    public static volatile int padButtons = 0;
    private static final AtomicInteger padDownLatch = new AtomicInteger(0);
    public static volatile float padLX = 0f;
    public static volatile float padLY = 0f;
    public static volatile float padRX = 0f;
    public static volatile float padRY = 0f;
    public static volatile float padHatX = 0f;
    public static volatile float padHatY = 0f;
    public static volatile float padL2 = 0f;
    public static volatile float padR2 = 0f;
    public static volatile boolean padActivo = false;
    public static volatile int padLayoutAuto = 2; // 1=PS, 2=Xbox, 4=Nintendo (CrowCountry Control Mode)

    /** Devuelve y limpia los flancos de pulsación ocurridos desde el último frame de Unity. */
    public static int consumePadDownLatch() {
        return padDownLatch.getAndSet(0);
    }
    private static volatile JuegoActivity instancia;
    private static final float[] motorNivel = { 0f, 0f };
    private static final long[] motorFinMs = { 0L, 0L };
    private static volatile long ultimaVibraMs = 0L;
    private static volatile float ultimaVibraInt = 0f;
    private static volatile boolean vibracionPrefCache = true;
    private static Boolean cacheConsolaBinaria = null;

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

    private static final String[] SECCIONES = { "Juego", "Sistema", "Imagen", "Controles", "Trucos" };
    private TextView ayudaMenu;

    /** Detecta consolas portátiles cuyo motor interno (ERM) suele ser binario on/off (p. ej. RG477M). */
    private static boolean esConsolaVibracionBinaria() {
        if (cacheConsolaBinaria != null) return cacheConsolaBinaria;
        StringBuilder sb = new StringBuilder();
        try {
            if (Build.MANUFACTURER != null) sb.append(Build.MANUFACTURER).append(' ');
            if (Build.BRAND != null) sb.append(Build.BRAND).append(' ');
            if (Build.MODEL != null) sb.append(Build.MODEL).append(' ');
            if (Build.DEVICE != null) sb.append(Build.DEVICE).append(' ');
            if (Build.PRODUCT != null) sb.append(Build.PRODUCT).append(' ');
            if (Build.HARDWARE != null) sb.append(Build.HARDWARE).append(' ');
        } catch (Throwable ignored) {}
        String s = sb.toString().toLowerCase(Locale.ROOT);
        boolean es = s.contains("anbernic") || s.contains("rg477") || s.contains("rg476")
                || s.contains("rg557") || s.contains("rg556") || s.contains("rg406")
                || s.contains("rg405") || s.contains("rg35") || s.contains("retroid")
                || s.contains("trimui") || s.contains("powkiddy");
        cacheConsolaBinaria = es;
        return es;
    }

    /** Vibra tanto los mandos conectados como el motor interno del dispositivo (RG477M, Odin 2, móvil). */
    public static void vibrar(float intensidad, float duracionSeg) {
        vibrar(intensidad, duracionSeg, 0);
    }

    public static void vibrar(float intensidad, float duracionSeg, int motorIndex) {
        JuegoActivity act = instancia;
        if (act == null || !vibracionPrefCache) return;
        vibrarConContext(act, intensidad, duracionSeg, motorIndex, false);
    }

    /** Permite probar la vibración también desde OpcionesActivity (proceso del lanzador). */
    static void probarVibracion(Context ctx) {
        if (ctx == null) return;
        ultimaVibraMs = 0L;
        ultimaVibraInt = 0f;
        motorNivel[0] = 0f;
        motorNivel[1] = 0f;
        motorFinMs[0] = 0L;
        motorFinMs[1] = 0L;
        vibrarConContext(ctx, 1.0f, 0.22f, 0, true);
    }

    /** Resumen breve del soporte de vibración detectado (para Controles). */
    static String diagnosticarVibracion(Context ctx) {
        int mandosMotor = 0;
        try {
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice d = InputDevice.getDevice(id);
                if (d == null || d.isVirtual()) continue;
                int src = d.getSources();
                if ((src & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
                        && (src & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
                    continue;
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    VibratorManager vm = d.getVibratorManager();
                    if (vm != null) {
                        int[] vids = vm.getVibratorIds();
                        if ((vids != null && vids.length > 0) || vm.getDefaultVibrator().hasVibrator()) {
                            mandosMotor++;
                        }
                    }
                } else {
                    @SuppressWarnings("deprecation")
                    Vibrator dv = d.getVibrator();
                    if (dv != null && dv.hasVibrator()) mandosMotor++;
                }
            }
        } catch (Throwable ignored) {}
        boolean sisOk = false;
        boolean ampOk = false;
        if (ctx != null) {
            try {
                if (Build.VERSION.SDK_INT >= 31) {
                    VibratorManager svm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                    if (svm != null) {
                        int[] ids = svm.getVibratorIds();
                        if (ids != null && ids.length > 0) {
                            for (int vid : ids) {
                                Vibrator v = svm.getVibrator(vid);
                                if (v != null && v.hasVibrator()) {
                                    sisOk = true;
                                    if (v.hasAmplitudeControl()) ampOk = true;
                                }
                            }
                        }
                        if (!sisOk && svm.getDefaultVibrator().hasVibrator()) {
                            sisOk = true;
                            ampOk = svm.getDefaultVibrator().hasAmplitudeControl();
                        }
                    }
                }
                if (!sisOk) {
                    @SuppressWarnings("deprecation")
                    Vibrator sv = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
                    if (sv != null && sv.hasVibrator()) {
                        sisOk = true;
                        ampOk = Build.VERSION.SDK_INT >= 26 && sv.hasAmplitudeControl();
                    }
                }
            } catch (Throwable ignored) {}
        }
        String sis = sisOk ? (esConsolaVibracionBinaria() || !ampOk ? "OK (on/off)" : "OK (amplitud)") : "No";
        return "Motor consola: " + sis + " · Mando con motor: " + mandosMotor;
    }

    static void vibrarConContext(Context ctx, float intensidad, float duracionSeg, int motorIndex, boolean forzarPrueba) {
        if (ctx == null) return;
        int idx = (motorIndex == 1) ? 1 : 0;
        int otro = 1 - idx;
        float clamped = Math.max(0f, Math.min(1f, intensidad));
        long now = SystemClock.uptimeMillis();

        if (!forzarPrueba && clamped <= 0.01f) {
            motorNivel[idx] = 0f;
            motorFinMs[idx] = 0L;
            // No cancelar el motor único de consola si el otro canal sigue activo (bug típico en dual-motor).
            if (motorNivel[otro] > 0.01f && now < motorFinMs[otro]) {
                return;
            }
            detenerVibracion();
            return;
        }

        // En motores únicos internos, distinguir ligeramente canal fuerte (0) y débil (1) sin caer bajo umbral.
        float scaled = (idx == 1) ? Math.min(1f, Math.max(0.28f, clamped * 0.78f)) : clamped;
        long rawDurMs = (duracionSeg <= 0f) ? 260L : Math.round(duracionSeg * 1000f);
        boolean consolaBinaria = esConsolaVibracionBinaria();
        long minDur = forzarPrueba ? 200L : (consolaBinaria ? (rawDurMs <= 25L ? 44L : 62L) : 24L);
        long durMs = Math.max(minDur, Math.min(2000L, rawDurMs));

        motorNivel[idx] = clamped;
        motorFinMs[idx] = now + durMs;

        // Evitar saturar el motor si PlayMaker llama everyFrame con el mismo nivel
        if (!forzarPrueba && duracionSeg <= 0f && now - ultimaVibraMs < 110L && Math.abs(scaled - ultimaVibraInt) < 0.14f) {
            return;
        }
        ultimaVibraMs = now;
        ultimaVibraInt = scaled;

        int amp = Math.max(48, Math.min(255, Math.round(scaled * 255f)));
        int ampWeak = Math.max(40, Math.min(255, Math.round(clamped * 255f)));
        // Para motores internos ERM/binarios (RG477M, Retroid, etc.) asegurar par máximo para que arranque.
        int ampSistema = (forzarPrueba || consolaBinaria || scaled >= 0.45f)
                ? VibrationEffect.DEFAULT_AMPLITUDE
                : Math.max(185, amp);

        // 1) Mandos físicos (USB / Bluetooth / Odin 2) con soporte de vibrador en InputDevice
        try {
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice d = InputDevice.getDevice(id);
                if (d == null || d.isVirtual()) continue;
                int src = d.getSources();
                if ((src & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
                        && (src & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
                    continue;
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    VibratorManager vm = d.getVibratorManager();
                    if (vm != null) {
                        int[] vids = vm.getVibratorIds();
                        if (vids != null && vids.length >= 2) {
                            Vibrator mv = vm.getVibrator(vids[idx]);
                            dispararVibrador(mv, durMs, idx == 1 ? ampWeak : amp, false);
                        } else if (vids != null && vids.length == 1) {
                            dispararVibrador(vm.getVibrator(vids[0]), durMs, amp, false);
                        } else {
                            dispararVibrador(vm.getDefaultVibrator(), durMs, amp, false);
                        }
                    }
                } else {
                    @SuppressWarnings("deprecation")
                    Vibrator dv = d.getVibrator();
                    dispararVibrador(dv, durMs, amp, false);
                }
            }
        } catch (Throwable ignored) {}

        // 2) Motor interno del sistema (RG477M / Retroid / Odin 2 / móviles).
        //    En API 31+ probamos cada ID de VibratorManager y, si ninguno responde, caemos a VIBRATOR_SERVICE.
        boolean disparoSistema = false;
        Set<Integer> idsUsados = new HashSet<>();
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager svm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (svm != null) {
                    int[] vids = svm.getVibratorIds();
                    if (vids != null && vids.length > 0) {
                        for (int vid : vids) {
                            if (idsUsados.add(vid)) {
                                if (dispararVibrador(svm.getVibrator(vid), durMs, ampSistema, true)) {
                                    disparoSistema = true;
                                }
                            }
                        }
                    }
                    if (!disparoSistema) {
                        Vibrator def = svm.getDefaultVibrator();
                        if (def != null && idsUsados.add(def.getId())) {
                            disparoSistema = dispararVibrador(def, durMs, ampSistema, true);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}

        if (!disparoSistema) {
            try {
                @SuppressWarnings("deprecation")
                Vibrator sv = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
                dispararVibrador(sv, durMs, ampSistema, true);
            } catch (Throwable ignored) {}
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean dispararVibrador(Vibrator v, long durMs, int amp, boolean esSistema) {
        if (v == null || !v.hasVibrator()) return false;
        int effAmp;
        if (esSistema && (esConsolaVibracionBinaria() || !v.hasAmplitudeControl() || amp == VibrationEffect.DEFAULT_AMPLITUDE)) {
            effAmp = VibrationEffect.DEFAULT_AMPLITUDE;
        } else {
            effAmp = (Build.VERSION.SDK_INT >= 26 && v.hasAmplitudeControl())
                    ? amp
                    : VibrationEffect.DEFAULT_AMPLITUDE;
        }

        if (Build.VERSION.SDK_INT >= 33 && esSistema) {
            try {
                VibrationEffect eff = VibrationEffect.createOneShot(durMs, effAmp);
                // USAGE_MEDIA evita bloqueos de "vibración táctil" en Android 14 / MediaTek / Anbernic.
                VibrationAttributes attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA);
                v.vibrate(eff, attrs);
                return true;
            } catch (Throwable ignored) {}
        }
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                VibrationEffect eff = VibrationEffect.createOneShot(durMs, effAmp);
                AudioAttributes aa = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                v.vibrate(eff, aa);
                return true;
            } catch (Throwable ignored) {}
            try {
                v.vibrate(VibrationEffect.createOneShot(durMs, effAmp));
                return true;
            } catch (Throwable ignored) {}
        }
        try {
            v.vibrate(durMs);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void detenerVibracion() {
        JuegoActivity act = instancia;
        motorNivel[0] = 0f;
        motorNivel[1] = 0f;
        motorFinMs[0] = 0L;
        motorFinMs[1] = 0L;
        ultimaVibraMs = 0L;
        ultimaVibraInt = 0f;
        try {
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice d = InputDevice.getDevice(id);
                if (d == null || d.isVirtual()) continue;
                int src = d.getSources();
                if ((src & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
                        && (src & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
                    continue;
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    VibratorManager vm = d.getVibratorManager();
                    if (vm != null) vm.cancel();
                } else {
                    @SuppressWarnings("deprecation")
                    Vibrator dv = d.getVibrator();
                    if (dv != null && dv.hasVibrator()) dv.cancel();
                }
            }
        } catch (Throwable ignored) {}
        if (act == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager svm = (VibratorManager) act.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (svm != null) svm.cancel();
            }
        } catch (Throwable ignored) {}
        try {
            @SuppressWarnings("deprecation")
            Vibrator sv = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
            if (sv != null && sv.hasVibrator()) sv.cancel();
        } catch (Throwable ignored) {}
    }

    /** Lee los bytes originales de un PNG en res/drawable-nodpi para cargarlo en Texture2D desde Unity. */
    public static byte[] leerDrawableBytes(String nombre) {
        JuegoActivity act = instancia;
        if (act == null || nombre == null || nombre.isEmpty()) return null;
        try {
            int resId = act.getResources().getIdentifier(nombre, "drawable", act.getPackageName());
            if (resId == 0) return null;
            try (InputStream in = act.getResources().openRawResource(resId);
                 ByteArrayOutputStream out = new ByteArrayOutputStream(32768)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Permite abrir el menú rápido desde el botón táctil de ajustes. */
    public static void abrirMenuDesdeUnity() {
        JuegoActivity act = instancia;
        if (act == null) return;
        act.runOnUiThread(() -> {
            if (!act.menuAbierto) {
                act.abrirMenu();
            }
        });
    }

    static int detectarControlModeDispositivo() {
        StringBuilder sb = new StringBuilder();
        try {
            if (android.os.Build.MANUFACTURER != null) sb.append(android.os.Build.MANUFACTURER).append(' ');
            if (android.os.Build.MODEL != null) sb.append(android.os.Build.MODEL).append(' ');
            if (android.os.Build.DEVICE != null) sb.append(android.os.Build.DEVICE).append(' ');
            if (android.os.Build.PRODUCT != null) sb.append(android.os.Build.PRODUCT).append(' ');
        } catch (Throwable ignored) {}
        StringBuilder padNames = new StringBuilder();
        try {
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice d = InputDevice.getDevice(id);
                if (d == null || d.isVirtual()) continue;
                int src = d.getSources();
                if ((src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                        || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
                    if (d.getName() != null) padNames.append(d.getName()).append(' ');
                }
            }
        } catch (Throwable ignored) {}
        String check = (padNames.toString() + " " + sb.toString()).toLowerCase(java.util.Locale.ROOT);
        if (check.contains("sony") || check.contains("dualshock") || check.contains("dualsense")
                || check.contains("playstation") || check.contains("ps4") || check.contains("ps5")) {
            return 1; // PlayStation
        }
        if (check.contains("xbox") || check.contains("x-box") || check.contains("microsoft") || check.contains("xinput")) {
            return 2; // Xbox
        }
        if (check.contains("nintendo") || check.contains("switch") || check.contains("pro controller")
                || check.contains("joy-con") || check.contains("anbernic") || check.contains("rg477")
                || check.contains("rg406") || check.contains("rg556") || check.contains("rg557")
                || check.contains("rg405") || check.contains("rg35") || check.contains("retroid")
                || check.contains("rp4") || check.contains("rp5") || check.contains("rpmini")
                || check.contains("odin") || check.contains("ayn") || check.contains("miyoo")
                || check.contains("trimui") || check.contains("powkiddy")) {
            return 4; // Nintendo (A right, B bottom, X top, Y left)
        }
        return 2; // Xbox default
    }

    static String nombreControlMode(int mode) {
        if (mode == 0 || mode == 1) return "PlayStation";
        if (mode == 4) return "Nintendo";
        return "Xbox";
    }

    private interface Valor {
        int leer();
        void poner(int v);
    }

    private FrameLayout overlayMenu;
    private LinearLayout pestanasMenu, filasMenu;
    private View btnVolverMenu;
    private Estilo.SmoothScrollView scrollMenu;

    private void actualizarBtnVolverMenu() {
        if (btnVolverMenu != null) {
            btnVolverMenu.setVisibility(Estilo.mostrarVolverTactil(this) ? View.VISIBLE : View.GONE);
        }
    }
    private TextView avisoMenu;
    private View avisoJuegoActual;
    private Runnable ocultarAvisoJuego;
    private final Runnable ocultarAvisoMenu = () -> {
        if (avisoMenu != null) {
            avisoMenu.animate().alpha(0f).setDuration(220)
                    .withEndAction(() -> avisoMenu.setVisibility(View.GONE)).start();
        }
    };
    private int seccionMenu = 0;
    private int vistaJuego = 0; // 0=principal, 1=guardar ranuras, 2=cargar ranuras
    private int filaIndice = 0;
    private long ultimoMovStickMs = 0L;
    private long ultimoMovStickHMs = 0L;
    private long ultimoMovKeyMs = 0L;
    private long ultimoAccionMenuMs = 0L;
    private boolean menuAbierto = false;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private static void resetPadState() {
        padButtons = 0;
        padDownLatch.set(0);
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
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER: return BIT_A;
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
        instancia = this;
        Ajustes.recargarDesdeArchivo(this);
        inicioRapido = getIntent() != null && getIntent().getBooleanExtra("inicio_rapido", false);
        vibracionPrefCache = Ajustes.vibracion(this);
        resetPadState();
        padActivo = Estilo.hayMando();
        padLayoutAuto = detectarControlModeDispositivo();
        Estilo.pantallaCompleta(this);
        construirMenuRapido();
        Logros.oyente = id -> runOnUiThread(() -> mostrarLogro(id));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null) {
            inicioRapido = intent.getBooleanExtra("inicio_rapido", false);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EDIT_TOUCH) {
            Ajustes.recargarDesdeArchivo(this);
            notificarUnity();
            if (menuAbierto) pintarSeccionMenu();
            Estilo.pantallaCompleta(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ajustes.recargarDesdeArchivo(this);
        if (menuAbierto && mUnityPlayer != null) {
            mUnityPlayer.pause();
        }
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        detenerVibracion();
        if (instancia == this) instancia = null;
        Logros.oyente = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        detenerVibracion();
        resetPadState();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Ajustes.recargarDesdeArchivo(this);
            vibracionPrefCache = Ajustes.vibracion(this);
            padActivo = Estilo.hayMando();
            padLayoutAuto = detectarControlModeDispositivo();
            Estilo.pantallaCompleta(this);
        }
    }

    public void abrirLogrosDesdeUnity() {
        runOnUiThread(() -> Logros.mostrarDialogo(this, () -> Estilo.pantallaCompleta(this)));
    }

    private int margenSuperiorSeguro() {
        int extra = 0;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                View decor = getWindow().getDecorView();
                if (decor != null && decor.getRootWindowInsets() != null
                        && decor.getRootWindowInsets().getDisplayCutout() != null) {
                    extra = decor.getRootWindowInsets().getDisplayCutout().getSafeInsetTop();
                }
            } catch (Throwable ignored) {}
        }
        return Estilo.dp(this, 28) + extra;
    }

    private ViewGroup contenedorAvisos() {
        ViewGroup content = findViewById(android.R.id.content);
        return content != null ? content : (ViewGroup) getWindow().getDecorView();
    }

    private void mostrarToastJuego(String msg) {
        final ViewGroup root = contenedorAvisos();
        if (ocultarAvisoJuego != null) {
            uiHandler.removeCallbacks(ocultarAvisoJuego);
            ocultarAvisoJuego = null;
        }
        if (avisoJuegoActual != null) {
            avisoJuegoActual.animate().cancel();
            ViewGroup prevParent = (avisoJuegoActual.getParent() instanceof ViewGroup)
                    ? (ViewGroup) avisoJuegoActual.getParent() : null;
            if (prevParent != null) prevParent.removeView(avisoJuegoActual);
            avisoJuegoActual = null;
        }

        LinearLayout toast = new LinearLayout(this);
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(236, 14, 18, 26));
        bg.setCornerRadius(Estilo.dp(this, 8));
        bg.setStroke(Estilo.dp(this, 1.5f), Estilo.AMBAR);
        toast.setBackground(bg);
        int ph = Estilo.dp(this, 16);
        int pv = Estilo.dp(this, 9);
        toast.setPadding(ph, pv, ph, pv);
        toast.setElevation(Estilo.dp(this, 12));

        TextView tv = Estilo.texto(this, msg, 12.5f, Estilo.TEXTO, true);
        tv.setMaxLines(2);
        tv.setGravity(Gravity.CENTER);
        toast.addView(tv);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = margenSuperiorSeguro();
        lp.leftMargin = Estilo.dp(this, 24);
        lp.rightMargin = Estilo.dp(this, 24);

        avisoJuegoActual = toast;
        root.addView(toast, lp);
        toast.setAlpha(0f);
        toast.animate().alpha(1f).setDuration(160).start();
        ocultarAvisoJuego = () -> toast.animate()
                .alpha(0f)
                .setDuration(220)
                .withEndAction(() -> {
                    ViewGroup p = (toast.getParent() instanceof ViewGroup) ? (ViewGroup) toast.getParent() : null;
                    if (p != null) p.removeView(toast);
                    if (avisoJuegoActual == toast) avisoJuegoActual = null;
                })
                .start();
        uiHandler.postDelayed(ocultarAvisoJuego, 2800);
    }

    private void mostrarLogro(String id) {
        Logros.Logro l = Logros.buscar(id);
        String titulo = l != null ? l.titulo : id;

        LinearLayout toast = new LinearLayout(this);
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        toast.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 12);
        toast.setPadding(p + 6, p, p + 8, p);
        toast.setElevation(Estilo.dp(this, 12));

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
        lp.topMargin = margenSuperiorSeguro();
        lp.leftMargin = Estilo.dp(this, 24);
        lp.rightMargin = Estilo.dp(this, 24);

        final ViewGroup root = contenedorAvisos();
        root.addView(toast, lp);
        toast.setAlpha(0f);
        toast.animate().alpha(1f).setDuration(220).start();
        uiHandler.postDelayed(() -> toast.animate()
                .alpha(0f)
                .setDuration(260)
                .withEndAction(() -> {
                    ViewGroup pr = (toast.getParent() instanceof ViewGroup) ? (ViewGroup) toast.getParent() : null;
                    if (pr != null) pr.removeView(toast);
                })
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
            if (kc == KeyEvent.KEYCODE_VOLUME_UP
                    || kc == KeyEvent.KEYCODE_VOLUME_DOWN
                    || kc == KeyEvent.KEYCODE_VOLUME_MUTE) {
                return super.dispatchKeyEvent(event);
            }
            if (action == KeyEvent.ACTION_DOWN) {
                boolean primerPulso = (event.getRepeatCount() == 0);
                long now = SystemClock.uptimeMillis();
                if (kc == KeyEvent.KEYCODE_BUTTON_L1 || kc == KeyEvent.KEYCODE_BUTTON_R1) {
                    if (primerPulso && now - ultimoAccionMenuMs >= 90L) {
                        ultimoAccionMenuMs = now;
                        int delta = (kc == KeyEvent.KEYCODE_BUTTON_R1) ? 1 : (SECCIONES.length - 1);
                        seccionMenu = (seccionMenu + delta) % SECCIONES.length;
                        vistaJuego = 0;
                        filaIndice = 0;
                        pintarSeccionMenu();
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_W) {
                    if (primerPulso || now - ultimoMovKeyMs >= 180L) {
                        ultimoMovKeyMs = now;
                        moverSeleccion(-1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_DOWN || kc == KeyEvent.KEYCODE_S) {
                    if (primerPulso || now - ultimoMovKeyMs >= 180L) {
                        ultimoMovKeyMs = now;
                        moverSeleccion(1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_A) {
                    if (primerPulso && now - ultimoAccionMenuMs >= 90L) {
                        ultimoAccionMenuMs = now;
                        cambiarFilaActual(-1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_RIGHT || kc == KeyEvent.KEYCODE_D) {
                    if (primerPulso && now - ultimoAccionMenuMs >= 90L) {
                        ultimoAccionMenuMs = now;
                        cambiarFilaActual(1);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_A
                        || kc == KeyEvent.KEYCODE_DPAD_CENTER
                        || kc == KeyEvent.KEYCODE_ENTER
                        || kc == KeyEvent.KEYCODE_NUMPAD_ENTER
                        || kc == KeyEvent.KEYCODE_SPACE) {
                    if (primerPulso && now - ultimoAccionMenuMs >= 120L) {
                        ultimoAccionMenuMs = now;
                        activarFilaActual();
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_B || kc == KeyEvent.KEYCODE_ESCAPE) {
                    if (primerPulso) {
                        if (seccionMenu == 0 && vistaJuego != 0) {
                            vistaJuego = 0;
                            filaIndice = 0;
                            pintarSeccionMenu();
                        } else {
                            cerrarMenu();
                        }
                    }
                    return true;
                }
            }
            return true;
        }

        int bit = bitParaTecla(kc);
        if (bit != 0) {
            if (action == KeyEvent.ACTION_DOWN) {
                padActivo = true;
                padButtons |= bit;
                if (event.getRepeatCount() == 0) {
                    // Latch para no perder pulsaciones rápidas entre frames de Unity ni repetir flancos.
                    padDownLatch.getAndAccumulate(bit, (prev, next) -> prev | next);
                }
            } else if (action == KeyEvent.ACTION_UP) {
                padButtons &= ~bit;
            }
            // Consumir el evento de mando aquí para evitar doble disparo con la cola nativa de Unity/Rewired.
            return true;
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
                    moverSeleccion(v > 0f ? 1 : -1);
                } else if (Math.abs(v) < 0.25f) {
                    ultimoMovStickMs = 0L;
                }

                float x = event.getAxisValue(MotionEvent.AXIS_X);
                float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
                float h = Math.abs(hatX) > Math.abs(x) ? hatX : x;
                if (Math.abs(h) > 0.55f && now - ultimoMovStickHMs >= 200L) {
                    ultimoMovStickHMs = now;
                    cambiarFilaActual(h > 0f ? 1 : -1);
                } else if (Math.abs(h) < 0.25f) {
                    ultimoMovStickHMs = 0L;
                }
            }
            return true;
        }

        if (esMando) {
            float lx = event.getAxisValue(MotionEvent.AXIS_X);
            float ly = event.getAxisValue(MotionEvent.AXIS_Y);
            float rxZ = event.getAxisValue(MotionEvent.AXIS_Z);
            float rxX = event.getAxisValue(MotionEvent.AXIS_RX);
            float rx = Math.abs(rxX) > Math.abs(rxZ) ? rxX : rxZ;
            float ryZ = event.getAxisValue(MotionEvent.AXIS_RZ);
            float ryY = event.getAxisValue(MotionEvent.AXIS_RY);
            float ry = Math.abs(ryY) > Math.abs(ryZ) ? ryY : ryZ;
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
            if (Math.abs(lx) > 0.22f || Math.abs(ly) > 0.22f
                    || Math.abs(rx) > 0.22f || Math.abs(ry) > 0.22f
                    || Math.abs(hx) > 0.22f || Math.abs(hy) > 0.22f
                    || l2 > 0.22f || r2 > 0.22f) {
                padActivo = true;
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    private void toggleMenu() {
        if (menuAbierto) {
            if (seccionMenu == 0 && vistaJuego != 0) {
                vistaJuego = 0;
                filaIndice = 0;
                pintarSeccionMenu();
            } else {
                cerrarMenu();
            }
        } else {
            abrirMenu();
        }
    }

    private void abrirMenu() {
        Ajustes.recargarDesdeArchivo(this);
        menuAbierto = true;
        seccionMenu = 0;
        vistaJuego = 0;
        filaIndice = 0;
        ultimoMovStickMs = 0L;
        ultimoMovStickHMs = 0L;
        ultimoMovKeyMs = 0L;
        detenerVibracion();
        resetPadState();
        pintarSeccionMenu();
        if (overlayMenu != null) {
            overlayMenu.setVisibility(View.VISIBLE);
            overlayMenu.bringToFront();
        }
        if (mUnityPlayer != null) {
            mUnityPlayer.pause();
        }
    }

    void cerrarMenu() {
        menuAbierto = false;
        vistaJuego = 0;
        if (overlayMenu != null) {
            overlayMenu.setVisibility(View.GONE);
        }
        if (mUnityPlayer != null) {
            mUnityPlayer.resume();
        }
        Estilo.pantallaCompleta(this);
    }

    void notificarUnity() {
        try {
            UnityPlayer.UnitySendMessage("PaisCoronario_AndroidBootstrap", "ReloadLauncherPrefs", "");
        } catch (Throwable ignored) {}
    }

    private void mostrarAvisoMenu(String msg) {
        if (avisoMenu == null) return;
        uiHandler.removeCallbacks(ocultarAvisoMenu);
        avisoMenu.setText(msg);
        avisoMenu.animate().cancel();
        avisoMenu.setAlpha(0f);
        avisoMenu.setVisibility(View.VISIBLE);
        avisoMenu.animate().alpha(1f).setDuration(180).start();
        uiHandler.postDelayed(ocultarAvisoMenu, 5500L);
    }

    private void repintarFilasMenu() {
        if (filasMenu == null) return;
        for (int i = 0; i < filasMenu.getChildCount(); i++) {
            Object tag = filasMenu.getChildAt(i).getTag();
            if (tag instanceof Object[]) {
                Object[] o = (Object[]) tag;
                if (o.length == 3 && o[2] instanceof Runnable) {
                    ((Runnable) o[2]).run();
                }
            }
        }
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
        card.setPadding(Estilo.dp(this, 26), Estilo.dp(this, 22), Estilo.dp(this, 26), Estilo.dp(this, 20));

        LinearLayout cabeceraMenu = new LinearLayout(this);
        cabeceraMenu.setOrientation(LinearLayout.HORIZONTAL);
        cabeceraMenu.setGravity(Gravity.CENTER_VERTICAL);
        cabeceraMenu.setClipChildren(false);
        cabeceraMenu.setClipToPadding(false);

        btnVolverMenu = Estilo.botonVolver(this, this::toggleMenu);
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(Estilo.dp(this, 42), Estilo.dp(this, 34));
        lpBack.rightMargin = Estilo.dp(this, 6);
        cabeceraMenu.addView(btnVolverMenu, lpBack);

        HorizontalScrollView hsvMenu = new HorizontalScrollView(this);
        hsvMenu.setHorizontalScrollBarEnabled(false);
        hsvMenu.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsvMenu.setFillViewport(true);
        hsvMenu.setFocusable(false);
        hsvMenu.setClipChildren(false);
        hsvMenu.setClipToPadding(false);

        pestanasMenu = new LinearLayout(this);
        pestanasMenu.setGravity(Gravity.CENTER_HORIZONTAL);
        pestanasMenu.setClipChildren(false);
        pestanasMenu.setClipToPadding(false);
        pestanasMenu.setPadding(0, Estilo.dp(this, 2), 0, Estilo.dp(this, 4));
        hsvMenu.addView(pestanasMenu, new FrameLayout.LayoutParams(-2, -2));
        cabeceraMenu.addView(hsvMenu, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(cabeceraMenu, new LinearLayout.LayoutParams(-1, -2));
        actualizarBtnVolverMenu();

        scrollMenu = new Estilo.SmoothScrollView(this);
        filasMenu = new LinearLayout(this);
        filasMenu.setOrientation(LinearLayout.VERTICAL);
        filasMenu.setClipChildren(true);
        filasMenu.setClipToPadding(true);
        filasMenu.setPadding(Estilo.dp(this, 6), Estilo.dp(this, 4), Estilo.dp(this, 6), Estilo.dp(this, 4));
        scrollMenu.addView(filasMenu);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = Estilo.dp(this, 6);
        slp.bottomMargin = Estilo.dp(this, 6);
        card.addView(scrollMenu, slp);

        avisoMenu = Estilo.avisoBanner(this, "");
        avisoMenu.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.bottomMargin = Estilo.dp(this, 6);
        card.addView(avisoMenu, alp);

        ayudaMenu = Estilo.texto(this, Idioma.t(this, "Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver"), 11, Estilo.TEXTO, false);
        ayudaMenu.setGravity(Gravity.CENTER);
        ayudaMenu.setBackground(Estilo.barra(this));
        ayudaMenu.setPadding(Estilo.dp(this, 16), Estilo.dp(this, 6), Estilo.dp(this, 16), Estilo.dp(this, 6));
        card.addView(ayudaMenu, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int[] tam = Estilo.tamanoPanel(this, true);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(tam[0], tam[1], Gravity.CENTER);
        overlayMenu.addView(card, clp);
        addContentView(overlayMenu, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pintarSeccionMenu();
    }

    private Properties leerMetaGuardados() {
        Properties props = new Properties();
        File metaFile = new File(Ajustes.carpetaSaves(this), "slots_meta.properties");
        if (metaFile.isFile()) {
            try (FileInputStream in = new FileInputStream(metaFile)) {
                props.load(in);
            } catch (IOException ignored) {}
        }
        return props;
    }

    private String descripcionRanura(int slot, Properties meta) {
        String base = (slot == 4) ? Idioma.t(this, "Guardado rápido") : (Idioma.t(this, "Ranura") + " " + slot);
        File sav = new File(Ajustes.carpetaSaves(this), "save" + slot + ".sav");
        if (!sav.isFile() || sav.length() <= 0) {
            return base + "  —  " + Idioma.t(this, "Vacía");
        }
        String room = meta.getProperty("slot." + slot + ".room", "").trim();
        String date = meta.getProperty("slot." + slot + ".date", "").trim();
        StringBuilder sb = new StringBuilder(base);
        if (!room.isEmpty()) sb.append("  ·  ").append(room);
        if (!date.isEmpty()) sb.append(" (").append(date).append(")");
        return sb.toString();
    }

    private void pintarSelectorRanuras(boolean guardar) {
        notaMenu(Idioma.t(this, guardar
                ? "Elige una ranura para guardar tu posición y progreso:"
                : "Elige una ranura para cargar:"));
        Properties meta = leerMetaGuardados();
        int[] orden = { 4, 1, 2, 3 };
        for (int s : orden) {
            final int slot = s;
            File sav = new File(Ajustes.carpetaSaves(this), "save" + slot + ".sav");
            boolean existe = sav.isFile() && sav.length() > 0;
            String icono = guardar ? "💾  " : "📂  ";
            String label = icono + descripcionRanura(slot, meta);
            botonAccion(label, slot == 4, () -> {
                if (!guardar && !existe) {
                    mostrarAvisoMenu(Idioma.t(this, "Esta ranura está vacía."));
                    return;
                }
                cerrarMenu();
                String method = guardar ? "QuickSaveSlot" : "QuickLoadSlot";
                try {
                    UnityPlayer.UnitySendMessage("PaisCoronario_AndroidBootstrap", method, String.valueOf(slot));
                } catch (Throwable ignored) {}
            });
        }
        botonAccion(Idioma.t(this, "↩  Volver"), false, () -> {
            vistaJuego = 0;
            filaIndice = 0;
            pintarSeccionMenu();
        });
    }

    private void pintarSeccionMenu() {
        if (pestanasMenu == null || filasMenu == null) return;
        actualizarBtnVolverMenu();
        uiHandler.removeCallbacks(ocultarAvisoMenu);
        if (avisoMenu != null) avisoMenu.setVisibility(View.GONE);
        if (scrollMenu != null) {
            scrollMenu.cancelarAnim();
            scrollMenu.scrollTo(0, 0);
        }
        if (ayudaMenu != null) {
            ayudaMenu.setText(Idioma.t(this, "Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver"));
        }

        boolean es43 = Estilo.esPantallaCuadrada(this);
        float tabSp = es43 ? 11.4f : 12.8f;
        int tabPadH = Estilo.dp(this, es43 ? 8 : 14);
        pestanasMenu.removeAllViews();
        for (int i = 0; i < SECCIONES.length; i++) {
            final int n = i;
            TextView t = Estilo.texto(this, Idioma.t(this, SECCIONES[i]), tabSp, i == seccionMenu ? Estilo.TEXTO : Estilo.TENUE, true);
            t.setShadowLayer(4, 0, 1, Color.argb(200, 0, 0, 0));
            t.setPadding(tabPadH, Estilo.dp(this, 7), tabPadH, Estilo.dp(this, 7));
            t.setBackground(Estilo.pestana(this, i == seccionMenu));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.setMargins(Estilo.dp(this, 2), 0, Estilo.dp(this, 2), 0);
            t.setOnClickListener(v -> { seccionMenu = n; vistaJuego = 0; filaIndice = 0; pintarSeccionMenu(); });
            pestanasMenu.addView(t, tp);
        }

        filasMenu.removeAllViews();
        switch (seccionMenu) {
            case 0: // Juego
                if (vistaJuego == 1) {
                    pintarSelectorRanuras(true);
                } else if (vistaJuego == 2) {
                    pintarSelectorRanuras(false);
                } else {
                    botonAccion(Idioma.t(this, "▶  Reanudar partida"), true, this::cerrarMenu);
                    botonAccion(Idioma.t(this, "💾  Guardar partida"), false, () -> {
                        vistaJuego = 1;
                        filaIndice = 0;
                        pintarSeccionMenu();
                    });
                    botonAccion(Idioma.t(this, "📂  Cargar partida"), false, () -> {
                        vistaJuego = 2;
                        filaIndice = 0;
                        pintarSeccionMenu();
                    });
                    int nLogros = Logros.desbloqueados(this).size();
                    botonAccion("🏆  " + Idioma.t(this, "Logros") + " (" + nLogros + " / " + Logros.TODOS.length + ")", false,
                            () -> {
                                if (overlayMenu != null) overlayMenu.setVisibility(View.INVISIBLE);
                                Logros.mostrarDialogo(this, () -> {
                                    if (overlayMenu != null) overlayMenu.setVisibility(View.VISIBLE);
                                    Estilo.pantallaCompleta(this);
                                });
                            });
                    botonAccion(Idioma.t(this, "⌂  Volver al Launcher"), false, () -> {
                        if (mUnityPlayer != null) {
                            try { mUnityPlayer.pause(); } catch (Throwable ignored) {}
                        }
                        Intent i = new Intent(this, LanzadorActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        i.putExtra("desde_juego", true);
                        startActivity(i);
                        finish();
                    });
                    botonAccion(Idioma.t(this, "✕  Salir del juego"), false, () -> {
                        finishAffinity();
                        System.exit(0);
                    });
                }
                break;

            case 1: // Sistema
                filaOpcion(Idioma.t(this, "Idioma"),
                        Idioma.opcionesCortas(this),
                        new Valor() {
                            public int leer() { return Ajustes.language(JuegoActivity.this); }
                            public void poner(int v) {
                                Ajustes.setLanguage(JuegoActivity.this, v);
                                notificarUnity();
                                pintarSeccionMenu();
                            }
                        });
                filaOpcion(Idioma.t(this, "Contador de FPS"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.fpsCounter(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setFpsCounter(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                break;

            case 2: // Imagen
                if ((Ajustes.upscaler(this) > 0 || Ajustes.visualFilter(this) > 0) && Ajustes.nativeFilter(this)) {
                    Ajustes.setNativeFilter(this, false);
                }
                filaOpcion(Idioma.t(this, "Filtro original del juego"),
                        Idioma.ta(this, "No (HD)", "Sí (Retro)"),
                        new Valor() {
                            public int leer() { return Ajustes.nativeFilter(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) {
                                boolean activar = (v == 1);
                                Ajustes.setNativeFilter(JuegoActivity.this, activar);
                                if (activar && (Ajustes.upscaler(JuegoActivity.this) > 0 || Ajustes.visualFilter(JuegoActivity.this) > 0)) {
                                    Ajustes.setUpscaler(JuegoActivity.this, 0);
                                    Ajustes.setVisualFilter(JuegoActivity.this, 0);
                                    repintarFilasMenu();
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "⚠ Se ha desactivado la mejora de nitidez / filtro visual.\nNo se pueden usar a la vez con el filtro original."));
                                }
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "↳ Filtro CRT (base)"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.crtFilter(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) {
                                Ajustes.setCrtFilter(JuegoActivity.this, v == 1);
                                if (!Ajustes.nativeFilter(JuegoActivity.this)) {
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "ℹ Solo actúa con «Filtro original del juego» activado."));
                                }
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "↳ Dithering PSX (base)"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.psxDither(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) {
                                Ajustes.setPsxDither(JuegoActivity.this, v == 1);
                                if (!Ajustes.nativeFilter(JuegoActivity.this)) {
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "ℹ Solo actúa con «Filtro original del juego» activado."));
                                }
                                notificarUnity();
                            }
                        });
                notaMenu(Idioma.t(this, "⚠ Los 2 subfiltros dependen del filtro original; incompatible con filtro visual y FSR/FXAA/CAS."));
                filaOpcion(Idioma.t(this, "Filtro visual"),
                        Idioma.ta(this, "Original", "PSX Retro", "CRT Trinitron", "VHS 1990", "Cine Survival", "Noir", "Visión Nocturna", "Colores Vivos", "Líneas de escaneo"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(8, Ajustes.visualFilter(JuegoActivity.this))); }
                            public void poner(int v) {
                                Ajustes.setVisualFilter(JuegoActivity.this, v);
                                if (v > 0 && Ajustes.nativeFilter(JuegoActivity.this)) {
                                    Ajustes.setNativeFilter(JuegoActivity.this, false);
                                    repintarFilasMenu();
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden usar a la vez con filtros visuales."));
                                }
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "Antialiasing / FSR"),
                        Idioma.ta(this, "Off", "FXAA", "AMD CAS", "AMD FSR 1.0", "FXAA + FSR 1.0"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(4, Ajustes.upscaler(JuegoActivity.this))); }
                            public void poner(int v) {
                                Ajustes.setUpscaler(JuegoActivity.this, v);
                                if (v > 0 && Ajustes.nativeFilter(JuegoActivity.this)) {
                                    Ajustes.setNativeFilter(JuegoActivity.this, false);
                                    repintarFilasMenu();
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden usar a la vez con mejoras de nitidez."));
                                }
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "Nitidez FSR / CAS"),
                        Idioma.ta(this, "Suave", "Media", "Alta", "Máxima"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(3, Ajustes.sharpness(JuegoActivity.this))); }
                            public void poner(int v) {
                                Ajustes.setSharpness(JuegoActivity.this, v);
                                if (Ajustes.upscaler(JuegoActivity.this) > 0 && Ajustes.nativeFilter(JuegoActivity.this)) {
                                    Ajustes.setNativeFilter(JuegoActivity.this, false);
                                    repintarFilasMenu();
                                    mostrarAvisoMenu(Idioma.t(JuegoActivity.this, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden usar a la vez con mejoras de nitidez."));
                                }
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "Escala de resolución"),
                        new String[] { "0.5x", "0.75x", "1.0x", "1.25x", "1.5x" },
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(4, Ajustes.resScale(JuegoActivity.this))); }
                            public void poner(int v) { Ajustes.setResScale(JuegoActivity.this, v); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Relación de aspecto"),
                        Idioma.ta(this, "Auto", "16:9", "4:3"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(2, Ajustes.aspectMode(JuegoActivity.this))); }
                            public void poner(int v) { Ajustes.setAspectMode(JuegoActivity.this, v); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Frecuencia objetivo"),
                        new String[] { "30 FPS", "60 FPS", "120 FPS" },
                        new Valor() {
                            public int leer() {
                                int cur = Ajustes.targetFps(JuegoActivity.this);
                                return cur == 30 ? 0 : (cur == 120 ? 2 : 1);
                            }
                            public void poner(int v) {
                                int[] vals = { 30, 60, 120 };
                                Ajustes.setTargetFps(JuegoActivity.this, vals[v]);
                                notificarUnity();
                            }
                        });
                break;

            case 3: // Controles
                filaOpcion(Idioma.t(this, "Controles táctiles"),
                        Idioma.ta(this, "Auto", "Siempre", "Desactivados"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(2, Ajustes.touchMode(JuegoActivity.this))); }
                            public void poner(int v) {
                                Ajustes.setTouchMode(JuegoActivity.this, v);
                                actualizarBtnVolverMenu();
                                notificarUnity();
                            }
                        });
                filaOpcion(Idioma.t(this, "Estilo de controles táctiles"),
                        Idioma.ta(this, "Crow Country", "Xbox"),
                        new Valor() {
                            public int leer() { return Ajustes.touchStyle(JuegoActivity.this); }
                            public void poner(int v) {
                                Ajustes.setTouchStyle(JuegoActivity.this, v);
                                notificarUnity();
                            }
                        });
                botonAccion(Idioma.t(this, "✋  Editar posición de controles táctiles"), false,
                        () -> startActivityForResult(new Intent(this, EditarTactilActivity.class), REQ_EDIT_TOUCH));
                filaOpcion(Idioma.t(this, "Disposición de botones"),
                        Idioma.ta(this, "Auto", "Xbox", "Nintendo", "PlayStation"),
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(3, Ajustes.padLayout(JuegoActivity.this))); }
                            public void poner(int v) { Ajustes.setPadLayout(JuegoActivity.this, v); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Vibración"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.vibracion(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) {
                                boolean on = (v == 1);
                                Ajustes.setVibracion(JuegoActivity.this, on);
                                vibracionPrefCache = on;
                                if (on) probarVibracion(JuegoActivity.this);
                                else detenerVibracion();
                                notificarUnity();
                            }
                        });
                botonAccion(Idioma.t(this, "📳  Probar vibración"), false, () -> {
                    probarVibracion(this);
                    mostrarAvisoMenu(diagnosticarVibracion(this));
                });
                notaMenu(diagnosticarVibracion(this));
                break;

            default: // Trucos
                filaOpcion(Idioma.t(this, "Salud infinita (Modo Dios)"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.cheatGod(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setCheatGod(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Munición infinita"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.cheatAmmo(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setCheatAmmo(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Reloj congelado (Rango S)"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.cheatTimer(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setCheatTimer(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Linterna potente"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.cheatBright(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setCheatBright(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Desbloquear extras (Steam)"),
                        Idioma.ta(this, "No", "Sí"),
                        new Valor() {
                            public int leer() { return Ajustes.cheatUnlock(JuegoActivity.this) ? 1 : 0; }
                            public void poner(int v) { Ajustes.setCheatUnlock(JuegoActivity.this, v == 1); notificarUnity(); }
                        });
                filaOpcion(Idioma.t(this, "Velocidad del juego"),
                        new String[] { "0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x" },
                        new Valor() {
                            public int leer() { return Math.max(0, Math.min(5, Ajustes.cheatSpeed(JuegoActivity.this))); }
                            public void poner(int v) { Ajustes.setCheatSpeed(JuegoActivity.this, v); notificarUnity(); }
                        });
                break;
        }
        asegurarIndiceInteractivo();
        actualizarFocoFila();
    }

    private void notaMenu(String texto) {
        TextView t = Estilo.texto(this, texto, 11.2f, Estilo.TENUE, false);
        t.setPadding(Estilo.dp(this, 14), Estilo.dp(this, 0), Estilo.dp(this, 14), Estilo.dp(this, 6));
        t.setTag(null);
        filasMenu.addView(t);
    }

    private void botonAccion(String texto, boolean principal, Runnable accion) {
        Button b = Estilo.boton(this, texto, principal);
        b.setTag(new Object[] { accion });
        b.setOnClickListener(v -> accion.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Estilo.dp(this, 6);
        filasMenu.addView(b, lp);
    }

    private void filaOpcion(String nombre, final String[] textos, final Valor valor) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(Estilo.dp(this, 22), Estilo.dp(this, 10), Estilo.dp(this, 22), Estilo.dp(this, 10));
        f.setBackground(Estilo.fila(this));
        TextView t = Estilo.texto(this, nombre, 13.5f, Estilo.TEXTO, false);
        t.setShadowLayer(3, 0, 1, Color.argb(200, 0, 0, 0));
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView v = Estilo.texto(this, "", 13.5f, Estilo.CIAN, true);
        v.setShadowLayer(3, 0, 1, Color.argb(200, 0, 0, 0));
        f.addView(v);
        final Runnable pintar = () -> {
            int idx = Math.max(0, Math.min(textos.length - 1, valor.leer()));
            v.setText("◀  " + textos[idx] + "  ▶");
        };
        pintar.run();
        f.setTag(new Object[] { textos, valor, pintar });
        f.setOnClickListener(view -> cambiarFila(view, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Estilo.dp(this, 6);
        filasMenu.addView(f, lp);
    }

    private static void cambiarFila(View fila, int paso) {
        Object tag = fila.getTag();
        if (!(tag instanceof Object[])) return;
        Object[] o = (Object[]) tag;
        if (o.length == 3) {
            String[] textos = (String[]) o[0];
            Valor valor = (Valor) o[1];
            int n = textos.length;
            valor.poner(((valor.leer() + paso) % n + n) % n);
            ((Runnable) o[2]).run();
        }
    }

    private boolean esInteractiva(View v) {
        return v != null && v.getTag() instanceof Object[];
    }

    private void asegurarIndiceInteractivo() {
        int count = filasMenu != null ? filasMenu.getChildCount() : 0;
        if (count <= 0) return;
        if (filaIndice >= 0 && filaIndice < count && esInteractiva(filasMenu.getChildAt(filaIndice))) return;
        for (int i = 0; i < count; i++) {
            if (esInteractiva(filasMenu.getChildAt(i))) {
                filaIndice = i;
                return;
            }
        }
        filaIndice = 0;
    }

    private void moverSeleccion(int delta) {
        int count = filasMenu != null ? filasMenu.getChildCount() : 0;
        if (count <= 0) return;
        int paso = delta >= 0 ? 1 : -1;
        int next = filaIndice;
        for (int tries = 0; tries < count; tries++) {
            next = (next + paso + count) % count;
            if (esInteractiva(filasMenu.getChildAt(next))) {
                filaIndice = next;
                break;
            }
        }
        actualizarFocoFila();
    }

    private void cambiarFilaActual(int paso) {
        if (filasMenu == null || filaIndice < 0 || filaIndice >= filasMenu.getChildCount()) return;
        cambiarFila(filasMenu.getChildAt(filaIndice), paso);
    }

    private void activarFilaActual() {
        if (filasMenu == null || filaIndice < 0 || filaIndice >= filasMenu.getChildCount()) return;
        View v = filasMenu.getChildAt(filaIndice);
        Object tag = v.getTag();
        if (tag instanceof Object[]) {
            Object[] o = (Object[]) tag;
            if (o.length == 1 && o[0] instanceof Runnable) {
                ((Runnable) o[0]).run();
                return;
            }
            if (o.length == 3) {
                cambiarFila(v, 1);
            }
        }
    }

    private void actualizarFocoFila() {
        if (filasMenu == null) return;
        int count = filasMenu.getChildCount();
        for (int i = 0; i < count; i++) {
            View v = filasMenu.getChildAt(i);
            boolean sel = (i == filaIndice) && esInteractiva(v);
            Estilo.aplicarFocoTarjeta(v, sel, 8);
            if (!esInteractiva(v)) {
                v.setAlpha(0.85f);
            }
            if (sel && scrollMenu != null) {
                scrollMenu.centrarSuave(v);
            }
        }
    }
}
