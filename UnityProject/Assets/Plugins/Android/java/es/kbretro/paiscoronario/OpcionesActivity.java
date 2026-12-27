package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Opciones por secciones (Juego, Imagen, Controles, Trucos, Créditos) estilo Ferrari-Chic.
 *  Con mando: arriba/abajo elige, izquierda/derecha o Ⓐ cambia, L1/R1 cambia de
 *  sección y Ⓑ vuelve. «Calidad gráfica» abre directamente la sección Imagen. */
public final class OpcionesActivity extends Activity {
    static final String SECCION = "seccion";
    private static final String[] SECCIONES = { "Juego", "Imagen", "Controles", "Trucos", "Créditos" };

    private int seccion;
    private LinearLayout pestanas, filas;
    private ImageView fondo;

    private interface Valor {
        int leer();
        void poner(int v);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        seccion = getIntent().getIntExtra(SECCION, 0);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);

        fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = getResources().getIdentifier("fondo_panoramico", "drawable", getPackageName());
        if (bgId != 0) fondo.setImageResource(bgId);
        fondo.setAlpha(0.35f);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 14);
        panel.setPadding(p, p, p, p);

        pestanas = new LinearLayout(this);
        pestanas.setGravity(Gravity.CENTER_HORIZONTAL);
        pestanas.setClipChildren(false);
        pestanas.setClipToPadding(false);
        pestanas.setPadding(0, Estilo.dp(this, 6), 0, Estilo.dp(this, 6));
        panel.addView(pestanas);

        ScrollView desplazar = new ScrollView(this);
        desplazar.setFocusable(false);
        filas = new LinearLayout(this);
        filas.setOrientation(LinearLayout.VERTICAL);
        filas.setClipChildren(false);
        filas.setClipToPadding(false);
        int fp = Estilo.dp(this, 12);
        filas.setPadding(fp, Estilo.dp(this, 8), fp, Estilo.dp(this, 8));
        desplazar.addView(filas);

        LinearLayout.LayoutParams lpd = new LinearLayout.LayoutParams(-1, 0, 1f);
        lpd.topMargin = Estilo.dp(this, 10);
        panel.addView(desplazar, lpd);

        TextView ayuda = Estilo.texto(this, "Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver", 12, Estilo.TENUE, false);
        ayuda.setGravity(Gravity.CENTER);
        panel.addView(ayuda);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        int m = Estilo.dp(this, 22);
        lp.setMargins(m * 2, m, m * 2, m);
        raiz.addView(panel, lp);

        setContentView(raiz);
        Estilo.pantallaCompleta(this);
        mostrar();
    }

    private void mostrar() {
        pestanas.removeAllViews();
        for (int i = 0; i < SECCIONES.length; i++) {
            final int n = i;
            TextView t = Estilo.texto(this, SECCIONES[i], 15, i == seccion ? Estilo.TEXTO : Estilo.TENUE, true);
            t.setPadding(Estilo.dp(this, 12), Estilo.dp(this, 6), Estilo.dp(this, 12), Estilo.dp(this, 6));
            if (i == seccion) {
                t.setBackground(Estilo.fondo(this, Color.argb(170, 196, 44, 58), 12));
            }
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.setMargins(Estilo.dp(this, 4), 0, Estilo.dp(this, 4), 0);
            t.setOnClickListener(v -> { seccion = n; mostrar(); });
            Estilo.foco(t, 12);
            pestanas.addView(t, tp);
        }

        filas.removeAllViews();
        final Context c = this;
        switch (seccion) {
            case 0:
                fila("Música del lanzador", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.MUSICA));
                int nLogros = Logros.desbloqueados(c).size();
                Button btnLogros = Estilo.boton(this, "🏆  Logros de Steam (" + nLogros + " / " + Logros.TODOS.length + ")", false);
                btnLogros.setOnClickListener(v -> startActivity(new android.content.Intent(this, LogrosActivity.class)));
                LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(-1, -2);
                lpl.topMargin = Estilo.dp(this, 6);
                lpl.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnLogros, lpl);
                Button btnImportar = Estilo.boton(this, "📁  Importar datos de PC (.zip / carpeta)", false);
                btnImportar.setOnClickListener(v -> {
                    startActivity(new android.content.Intent(this, LanzadorActivity.class)
                            .putExtra("importar_datos", true));
                    finish();
                });
                LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(-1, -2);
                lpi.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnImportar, lpi);
                restablecer();
                break;

            case 1:
                fila("Relación de aspecto",
                        new String[] { "Auto (16:9 / 4:3)", "Forzar 16:9", "Forzar 4:3" },
                        new PrefValor(c, PrefValor.ASPECT));
                fila("Frecuencia objetivo",
                        new String[] { "30 FPS", "60 FPS", "120 FPS" },
                        new PrefValor(c, PrefValor.FPS));
                fila("Escala de resolución",
                        new String[] { "0.5x (Rápido)", "0.75x (Equilibrado)", "1.0x (Nativa)", "1.25x (Nítido)", "1.5x (Ultra)" },
                        new PrefValor(c, PrefValor.RES_SCALE));
                fila("Antialiasing / Reescalado",
                        new String[] { "Desactivado", "FXAA", "AMD CAS (Nitidez)", "AMD FSR 1.0", "FXAA + AMD FSR 1.0" },
                        new PrefValor(c, PrefValor.UPSCALER));
                fila("Nitidez FSR / CAS",
                        new String[] { "Suave", "Media", "Alta", "Máxima" },
                        new PrefValor(c, PrefValor.SHARPNESS));
                fila("Filtro visual",
                        new String[] { "Original", "PSX Retro (Dither)", "CRT Trinitron", "VHS Terror 1990", "Cine Survival", "Noir (B/N)", "Visión Nocturna", "Colores Vivos" },
                        new PrefValor(c, PrefValor.VISUAL_FILTER));
                fila("Filtro original del juego", new String[] { "No (HD nativo)", "Sí (Retro 416p)" }, new PrefValor(c, PrefValor.NATIVE_FILTER));
                fila("Filtro CRT (base)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CRT));
                fila("Dithering PSX (base)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.DITHER));
                restablecer();
                break;

            case 2:
                fila("Controles táctiles",
                        new String[] { "Automático (mando/táctil)", "Siempre visibles", "Desactivados" },
                        new PrefValor(c, PrefValor.TOUCH));
                nota("Mando físico: " + (Estilo.hayMando() ? "Detectado" : "No detectado (táctil disponible automáticamente)"));
                restablecer();
                break;

            case 3:
                fila("Salud infinita (Modo Dios)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CHEAT_GOD));
                fila("Munición infinita", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CHEAT_AMMO));
                fila("Reloj congelado (Rango S)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CHEAT_TIMER));
                fila("Linterna potente (Sin oscuridad)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CHEAT_BRIGHT));
                fila("Desbloquear extras (Steam)", new String[] { "No", "Sí" }, new PrefValor(c, PrefValor.CHEAT_UNLOCK));
                fila("Velocidad del juego",
                        new String[] { "0.5x (Lento)", "0.75x", "1x (Normal)", "1.25x", "1.5x", "2x (Turbo)" },
                        new PrefValor(c, PrefValor.CHEAT_SPEED));
                restablecer();
                break;

            default:
                nota("Crow Country · Android Port · versión " + version() + "\n"
                        + "KB-retro\n\n"
                        + "Sin assets con copyright en la APK.\n"
                        + "Los datos del juego y la banda sonora se importan desde tu copia legal de PC.");
                break;
        }
        if (filas.getChildCount() > 0) filas.getChildAt(0).requestFocus();
    }

    private static final class PrefValor implements Valor {
        static final int MUSICA = 0;
        static final int ASPECT = 1;
        static final int FPS = 2;
        static final int CRT = 3;
        static final int DITHER = 4;
        static final int TOUCH = 5;
        static final int UPSCALER = 6;
        static final int RES_SCALE = 7;
        static final int SHARPNESS = 8;
        static final int VISUAL_FILTER = 9;
        static final int CHEAT_GOD = 10;
        static final int CHEAT_AMMO = 11;
        static final int CHEAT_TIMER = 12;
        static final int CHEAT_BRIGHT = 13;
        static final int CHEAT_UNLOCK = 14;
        static final int CHEAT_SPEED = 15;
        static final int NATIVE_FILTER = 16;
        private static final int[] FPS_VALS = { 30, 60, 120 };

        private final Context c;
        private final int tipo;

        PrefValor(Context c, int tipo) {
            this.c = c;
            this.tipo = tipo;
        }

        @Override public int leer() {
            switch (tipo) {
                case MUSICA: return Ajustes.musicaLanzador(c) ? 1 : 0;
                case ASPECT: return Math.max(0, Math.min(2, Ajustes.aspectMode(c)));
                case FPS: {
                    int cur = Ajustes.targetFps(c);
                    for (int i = 0; i < FPS_VALS.length; i++) if (FPS_VALS[i] == cur) return i;
                    return 1;
                }
                case NATIVE_FILTER: return Ajustes.nativeFilter(c) ? 1 : 0;
                case CRT: return Ajustes.crtFilter(c) ? 1 : 0;
                case DITHER: return Ajustes.psxDither(c) ? 1 : 0;
                case TOUCH: return Math.max(0, Math.min(2, Ajustes.touchMode(c)));
                case UPSCALER: return Math.max(0, Math.min(4, Ajustes.upscaler(c)));
                case RES_SCALE: return Math.max(0, Math.min(4, Ajustes.resScale(c)));
                case SHARPNESS: return Math.max(0, Math.min(3, Ajustes.sharpness(c)));
                case VISUAL_FILTER: return Math.max(0, Math.min(7, Ajustes.visualFilter(c)));
                case CHEAT_GOD: return Ajustes.cheatGod(c) ? 1 : 0;
                case CHEAT_AMMO: return Ajustes.cheatAmmo(c) ? 1 : 0;
                case CHEAT_TIMER: return Ajustes.cheatTimer(c) ? 1 : 0;
                case CHEAT_BRIGHT: return Ajustes.cheatBright(c) ? 1 : 0;
                case CHEAT_UNLOCK: return Ajustes.cheatUnlock(c) ? 1 : 0;
                case CHEAT_SPEED: return Math.max(0, Math.min(5, Ajustes.cheatSpeed(c)));
                default: return 0;
            }
        }

        @Override public void poner(int v) {
            switch (tipo) {
                case MUSICA:
                    Ajustes.setMusicaLanzador(c, v == 1);
                    MusicaLanzador.actualizar(c);
                    break;
                case ASPECT:
                    Ajustes.setAspectMode(c, v);
                    break;
                case FPS:
                    Ajustes.setTargetFps(c, FPS_VALS[v]);
                    break;
                case NATIVE_FILTER:
                    Ajustes.setNativeFilter(c, v == 1);
                    break;
                case CRT:
                    Ajustes.setCrtFilter(c, v == 1);
                    break;
                case DITHER:
                    Ajustes.setPsxDither(c, v == 1);
                    break;
                case TOUCH:
                    Ajustes.setTouchMode(c, v);
                    break;
                case UPSCALER:
                    Ajustes.setUpscaler(c, v);
                    break;
                case RES_SCALE:
                    Ajustes.setResScale(c, v);
                    break;
                case SHARPNESS:
                    Ajustes.setSharpness(c, v);
                    break;
                case VISUAL_FILTER:
                    Ajustes.setVisualFilter(c, v);
                    break;
                case CHEAT_GOD:
                    Ajustes.setCheatGod(c, v == 1);
                    break;
                case CHEAT_AMMO:
                    Ajustes.setCheatAmmo(c, v == 1);
                    break;
                case CHEAT_TIMER:
                    Ajustes.setCheatTimer(c, v == 1);
                    break;
                case CHEAT_BRIGHT:
                    Ajustes.setCheatBright(c, v == 1);
                    break;
                case CHEAT_UNLOCK:
                    Ajustes.setCheatUnlock(c, v == 1);
                    break;
                case CHEAT_SPEED:
                    Ajustes.setCheatSpeed(c, v);
                    break;
                default:
                    break;
            }
        }
    }

    private void fila(String nombre, final String[] textos, final Valor valor) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        int p = Estilo.dp(this, 10);
        f.setPadding(p * 2, p, p * 2, p);
        f.setBackground(Estilo.fondo(this, Color.argb(135, 34, 40, 56), 12));
        TextView t = Estilo.texto(this, nombre, 15, Estilo.TEXTO, false);
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView v = Estilo.texto(this, "", 15, Estilo.CIAN, true);
        f.addView(v);
        final Runnable pintar = () -> {
            int idx = Math.max(0, Math.min(textos.length - 1, valor.leer()));
            v.setText("◀  " + textos[idx] + "  ▶");
        };
        pintar.run();
        f.setTag(new Object[] { textos, valor, pintar });
        f.setOnClickListener(view -> cambiar(view, 1));
        Estilo.foco(f, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Estilo.dp(this, 6);
        filas.addView(f, lp);
    }

    private static void cambiar(View fila, int paso) {
        Object tag = fila.getTag();
        if (!(tag instanceof Object[])) return;
        Object[] o = (Object[]) tag;
        String[] textos = (String[]) o[0];
        Valor valor = (Valor) o[1];
        int n = textos.length;
        valor.poner(((valor.leer() + paso) % n + n) % n);
        ((Runnable) o[2]).run();
    }

    private void nota(String texto) {
        TextView t = Estilo.texto(this, texto, 13, Estilo.TENUE, false);
        t.setPadding(Estilo.dp(this, 20), Estilo.dp(this, 10), Estilo.dp(this, 20), Estilo.dp(this, 8));
        filas.addView(t);
    }

    private void restablecer() {
        Button b = Estilo.boton(this, "Restablecer esta sección", false);
        b.setOnClickListener(v -> {
            SharedPreferences.Editor e = Ajustes.prefs(this).edit();
            switch (seccion) {
                case 0:
                    e.remove(Ajustes.K_MUSICA);
                    break;
                case 1:
                    e.remove(Ajustes.K_ASPECT)
                     .remove(Ajustes.K_TARGET_FPS)
                     .remove(Ajustes.K_RES_SCALE)
                     .remove(Ajustes.K_UPSCALER)
                     .remove(Ajustes.K_SHARPNESS)
                     .remove(Ajustes.K_VISUAL_FILTER)
                     .remove(Ajustes.K_NATIVE_FILTER)
                     .remove(Ajustes.K_CRT_FILTER)
                     .remove(Ajustes.K_PSX_DITHER);
                    break;
                case 2:
                    e.remove(Ajustes.K_TOUCH_MODE);
                    break;
                case 3:
                    e.remove(Ajustes.K_CHEAT_GOD)
                     .remove(Ajustes.K_CHEAT_AMMO)
                     .remove(Ajustes.K_CHEAT_TIMER)
                     .remove(Ajustes.K_CHEAT_BRIGHT)
                     .remove(Ajustes.K_CHEAT_UNLOCK)
                     .remove(Ajustes.K_CHEAT_SPEED);
                    break;
                default:
                    break;
            }
            e.apply();
            Ajustes.sincronizarArchivo(this);
            MusicaLanzador.actualizar(this);
            mostrar();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Estilo.dp(this, 10);
        filas.addView(b, lp);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean abajo = e.getAction() == KeyEvent.ACTION_DOWN;
        View foco = getCurrentFocus();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
            if (abajo) {
                seccion = (seccion + (k == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : SECCIONES.length - 1)) % SECCIONES.length;
                mostrar();
            }
            return true;
        }
        if ((k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)
                && foco != null && foco.getTag() instanceof Object[]) {
            if (abajo) cambiar(foco, k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A) {
            if (!abajo && foco != null) foco.performClick();
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK) {
            if (!abajo) finish();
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
    protected void onStop() {
        MusicaLanzador.salir();
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean tiene) {
        super.onWindowFocusChanged(tiene);
        if (tiene) Estilo.pantallaCompleta(this);
    }
}
