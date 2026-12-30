package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Opciones por secciones (Juego, Sistema, Imagen, Controles, Trucos, Créditos).
 *  Con mando: arriba/abajo elige, izquierda/derecha o Ⓐ cambia, L1/R1 cambia de
 *  sección y Ⓑ vuelve. «Calidad gráfica» abre directamente la sección Imagen. */
public final class OpcionesActivity extends Activity {
    static final String SECCION = "seccion";
    static final int SEC_SISTEMA = 1;
    static final int SEC_IMAGEN = 2;
    private static final int REQ_BSO = 3001;
    private static final String[] SECCIONES = { "Juego", "Sistema", "Imagen", "Controles", "Trucos", "Créditos" };

    private int seccion;
    private LinearLayout pestanas, filas;
    private View btnVolver;
    private Estilo.SmoothScrollView desplazar;
    private TextView aviso;
    private TextView notaBso;
    private TextView ayuda;
    private ImageView fondo;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable ocultarAviso = () -> {
        if (aviso != null) {
            aviso.animate().alpha(0f).setDuration(220)
                    .withEndAction(() -> aviso.setVisibility(View.GONE)).start();
        }
    };

    private void actualizarBtnVolver() {
        if (btnVolver != null) {
            btnVolver.setVisibility(Estilo.mostrarVolverTactil(this) ? View.VISIBLE : View.GONE);
        }
    }

    private void refrescarNotaBso() {
        if (notaBso != null) {
            notaBso.setText(MusicaLanzador.estado(this));
            notaBso.setTextColor(MusicaLanzador.estaSonando() ? Estilo.TENUE : Estilo.AMBAR);
        }
    }

    private interface Valor {
        int leer();
        void poner(int v);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        seccion = getIntent().getIntExtra(SECCION, 0);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);

        fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = Estilo.fondoPantalla(this);
        if (bgId != 0) fondo.setImageResource(bgId);
        fondo.setAlpha(0.35f);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(this));
        boolean esCuad = Estilo.esPantallaCuadrada(this);
        panel.setPadding(Estilo.dp(this, esCuad ? 20 : 24), Estilo.dp(this, esCuad ? 18 : 20),
                Estilo.dp(this, esCuad ? 20 : 24), Estilo.dp(this, esCuad ? 16 : 18));

        LinearLayout cabecera = new LinearLayout(this);
        cabecera.setOrientation(LinearLayout.HORIZONTAL);
        cabecera.setGravity(Gravity.CENTER_VERTICAL);
        cabecera.setClipChildren(false);
        cabecera.setClipToPadding(false);

        btnVolver = Estilo.botonVolver(this, this::finish);
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(Estilo.dp(this, 42), Estilo.dp(this, 34));
        lpBack.rightMargin = Estilo.dp(this, 6);
        cabecera.addView(btnVolver, lpBack);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.setFillViewport(true);
        hsv.setFocusable(false);
        hsv.setClipChildren(false);
        hsv.setClipToPadding(false);

        pestanas = new LinearLayout(this);
        pestanas.setGravity(Gravity.CENTER_HORIZONTAL);
        pestanas.setClipChildren(false);
        pestanas.setClipToPadding(false);
        pestanas.setPadding(0, Estilo.dp(this, 4), 0, Estilo.dp(this, 4));
        hsv.addView(pestanas, new FrameLayout.LayoutParams(-2, -2));
        cabecera.addView(hsv, new LinearLayout.LayoutParams(0, -2, 1f));
        panel.addView(cabecera, new LinearLayout.LayoutParams(-1, -2));
        actualizarBtnVolver();

        desplazar = new Estilo.SmoothScrollView(this);
        filas = new LinearLayout(this);
        filas.setOrientation(LinearLayout.VERTICAL);
        filas.setClipChildren(true);
        filas.setClipToPadding(true);
        int fp = Estilo.dp(this, 6);
        filas.setPadding(fp, Estilo.dp(this, 4), fp, Estilo.dp(this, 4));
        desplazar.addView(filas);

        LinearLayout.LayoutParams lpd = new LinearLayout.LayoutParams(-1, 0, 1f);
        lpd.topMargin = Estilo.dp(this, 6);
        lpd.bottomMargin = Estilo.dp(this, 6);
        panel.addView(desplazar, lpd);

        aviso = Estilo.avisoBanner(this, "");
        aviso.setVisibility(View.GONE);
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(-1, -2);
        lpa.bottomMargin = Estilo.dp(this, 6);
        panel.addView(aviso, lpa);

        ayuda = Estilo.texto(this, Idioma.t(this, "Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver"), 12, Estilo.TEXTO, false);
        ayuda.setGravity(Gravity.CENTER);
        ayuda.setBackground(Estilo.barra(this));
        ayuda.setPadding(Estilo.dp(this, 18), Estilo.dp(this, 7), Estilo.dp(this, 18), Estilo.dp(this, 7));
        panel.addView(ayuda, new LinearLayout.LayoutParams(-1, -2));

        int[] sz = Estilo.tamanoPanel(this, false);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz[0], sz[1], Gravity.CENTER);
        raiz.addView(panel, lp);

        setContentView(raiz);
        Estilo.pantallaCompleta(this);
        mostrar();
    }

    private void mostrarAviso(String msg) {
        if (aviso == null) return;
        uiHandler.removeCallbacks(ocultarAviso);
        aviso.setText(msg);
        aviso.animate().cancel();
        aviso.setAlpha(0f);
        aviso.setVisibility(View.VISIBLE);
        aviso.animate().alpha(1f).setDuration(180).start();
        uiHandler.postDelayed(ocultarAviso, 5500L);
    }

    private void repintarFilas() {
        for (int i = 0; i < filas.getChildCount(); i++) {
            Object tag = filas.getChildAt(i).getTag();
            if (tag instanceof Object[]) {
                Object[] o = (Object[]) tag;
                if (o.length == 3 && o[2] instanceof Runnable) {
                    ((Runnable) o[2]).run();
                }
            }
        }
    }

    private void normalizarConflictoFiltros() {
        boolean tieneMejora = Ajustes.upscaler(this) > 0 || Ajustes.visualFilter(this) > 0;
        if (tieneMejora && Ajustes.nativeFilter(this)) {
            Ajustes.setNativeFilter(this, false);
        }
    }

    private void mostrar() {
        actualizarBtnVolver();
        uiHandler.removeCallbacks(ocultarAviso);
        if (aviso != null) aviso.setVisibility(View.GONE);
        notaBso = null;
        if (desplazar != null) {
            desplazar.cancelarAnim();
            desplazar.scrollTo(0, 0);
        }
        if (ayuda != null) {
            ayuda.setText(Idioma.t(this, "Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver"));
        }

        boolean esCuad = Estilo.esPantallaCuadrada(this);
        pestanas.removeAllViews();
        for (int i = 0; i < SECCIONES.length; i++) {
            final int n = i;
            TextView t = Estilo.texto(this, Idioma.t(this, SECCIONES[i]), esCuad ? 11.2f : 13.0f, i == seccion ? Estilo.TEXTO : Estilo.TENUE, true);
            t.setShadowLayer(4, 0, 1, Color.argb(200, 0, 0, 0));
            t.setPadding(Estilo.dp(this, esCuad ? 7 : 14), Estilo.dp(this, 8), Estilo.dp(this, esCuad ? 7 : 14), Estilo.dp(this, 8));
            t.setBackground(Estilo.pestana(this, i == seccion));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.setMargins(Estilo.dp(this, esCuad ? 2 : 3), 0, Estilo.dp(this, esCuad ? 2 : 3), 0);
            t.setOnClickListener(v -> { seccion = n; mostrar(); });
            Estilo.foco(t, 8, null);
            pestanas.addView(t, tp);
        }

        filas.removeAllViews();
        final Context c = this;
        switch (seccion) {
            case 0:
                int nLogros = Logros.desbloqueados(c).size();
                Button btnLogros = Estilo.boton(this, "🏆  " + Idioma.t(c, "Logros") + " (" + nLogros + " / " + Logros.TODOS.length + ")", false);
                Estilo.foco(btnLogros, 8, () -> desplazar.centrarSuave(btnLogros));
                btnLogros.setOnClickListener(v -> startActivity(new android.content.Intent(this, LogrosActivity.class)));
                LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(-1, -2);
                lpl.topMargin = Estilo.dp(this, 6);
                lpl.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnLogros, lpl);
                Button btnImportar = Estilo.boton(this, Idioma.t(c, "📁  Importar datos de PC (.zip / carpeta)"), false);
                Estilo.foco(btnImportar, 8, () -> desplazar.centrarSuave(btnImportar));
                btnImportar.setOnClickListener(v -> {
                    startActivity(new android.content.Intent(this, LanzadorActivity.class)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra("importar_datos", true));
                    finish();
                });
                LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(-1, -2);
                lpi.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnImportar, lpi);
                break;

            case 1:
                fila(Idioma.t(c, "Idioma"), Idioma.opciones(c), new PrefValor(c, PrefValor.LANGUAGE));
                fila(Idioma.t(c, "Contador de FPS"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.FPS_COUNTER));
                fila(Idioma.t(c, "Música del lanzador"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.MUSICA));
                notaBso = nota(MusicaLanzador.estado(c));
                refrescarNotaBso();
                Button btnBso = Estilo.boton(this, Idioma.t(c, "🎵  Elegir música del lanzador (.mp3 / .ogg)"), false);
                Estilo.foco(btnBso, 8, () -> desplazar.centrarSuave(btnBso));
                btnBso.setOnClickListener(v -> abrirSelectorBso());
                LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(-1, -2);
                lpb.topMargin = Estilo.dp(this, 2);
                lpb.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnBso, lpb);
                restablecer();
                break;

            case 2:
                normalizarConflictoFiltros();
                fila(Idioma.t(c, "Filtro original del juego"), Idioma.ta(c, "No (HD nativo)", "Sí (Retro 416p)"), new PrefValor(c, PrefValor.NATIVE_FILTER));
                fila(Idioma.t(c, "↳ Filtro CRT (base)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CRT));
                fila(Idioma.t(c, "↳ Dithering PSX (base)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.DITHER));
                nota(Idioma.t(c, "⚠ El filtro original y sus 2 subfiltros solo actúan en modo Retro y son incompatibles con nuestro filtro visual y FSR/FXAA/CAS."));
                fila(Idioma.t(c, "Filtro visual"),
                        Idioma.ta(c, "Original", "PSX Retro (Dither)", "CRT Trinitron", "VHS Terror 1990", "Cine Survival", "Noir (B/N)", "Visión Nocturna", "Colores Vivos", "Líneas de escaneo"),
                        new PrefValor(c, PrefValor.VISUAL_FILTER));
                fila(Idioma.t(c, "Antialiasing / Reescalado"),
                        Idioma.ta(c, "Desactivado", "FXAA", "AMD CAS (Nitidez)", "AMD FSR 1.0", "FXAA + AMD FSR 1.0"),
                        new PrefValor(c, PrefValor.UPSCALER));
                fila(Idioma.t(c, "Nitidez FSR / CAS"),
                        Idioma.ta(c, "Suave", "Media", "Alta", "Máxima"),
                        new PrefValor(c, PrefValor.SHARPNESS));
                fila(Idioma.t(c, "Escala de resolución"),
                        Idioma.ta(c, "0.5x (Rápido)", "0.75x (Equilibrado)", "1.0x (Nativa)", "1.25x (Nítido)", "1.5x (Ultra)"),
                        new PrefValor(c, PrefValor.RES_SCALE));
                fila(Idioma.t(c, "Relación de aspecto"),
                        Idioma.ta(c, "Auto (16:9 / 4:3)", "Forzar 16:9", "Forzar 4:3"),
                        new PrefValor(c, PrefValor.ASPECT));
                fila(Idioma.t(c, "Frecuencia objetivo"),
                        new String[] { "30 FPS", "60 FPS", "120 FPS" },
                        new PrefValor(c, PrefValor.FPS));
                restablecer();
                break;

            case 3:
                fila(Idioma.t(c, "Controles táctiles"),
                        Idioma.ta(c, "Automático (mando/táctil)", "Siempre visibles", "Desactivados"),
                        new PrefValor(c, PrefValor.TOUCH));
                fila(Idioma.t(c, "Estilo de controles táctiles"),
                        Idioma.ta(c, "Crow Country", "Xbox"),
                        new PrefValor(c, PrefValor.TOUCH_STYLE));
                Button btnEditarTactil = Estilo.boton(this, Idioma.t(c, "✋  Editar posición de controles táctiles"), false);
                Estilo.foco(btnEditarTactil, 8, () -> desplazar.centrarSuave(btnEditarTactil));
                btnEditarTactil.setOnClickListener(v -> startActivity(
                        new android.content.Intent(this, EditarTactilActivity.class)
                                .putExtra("desde_lanzador", true)));
                LinearLayout.LayoutParams lpe = new LinearLayout.LayoutParams(-1, -2);
                lpe.topMargin = Estilo.dp(this, 2);
                lpe.bottomMargin = Estilo.dp(this, 6);
                filas.addView(btnEditarTactil, lpe);
                fila(Idioma.t(c, "Disposición de botones"),
                        Idioma.ta(c, "Auto (dispositivo)", "Xbox (A/B/X/Y)", "Nintendo (A/B/X/Y)", "PlayStation (×/○/□/△)"),
                        new PrefValor(c, PrefValor.PAD_LAYOUT));
                fila(Idioma.t(c, "Vibración"),
                        Idioma.ta(c, "No", "Sí (mandos y consola)"),
                        new PrefValor(c, PrefValor.VIBRATE));
                Button btnVib = Estilo.boton(this, Idioma.t(c, "📳  Probar vibración"), false);
                Estilo.foco(btnVib, 8, () -> desplazar.centrarSuave(btnVib));
                btnVib.setOnClickListener(v -> {
                    JuegoActivity.probarVibracion(c);
                    mostrarAviso(JuegoActivity.diagnosticarVibracion(c));
                });
                LinearLayout.LayoutParams lpv = new LinearLayout.LayoutParams(-2, -2);
                lpv.gravity = Gravity.CENTER_HORIZONTAL;
                lpv.topMargin = Estilo.dp(this, 6);
                lpv.bottomMargin = Estilo.dp(this, 4);
                filas.addView(btnVib, lpv);
                String detLayout = JuegoActivity.nombreControlMode(JuegoActivity.detectarControlModeDispositivo());
                nota(Idioma.t(c, "Mando físico:") + " " + Idioma.t(c, Estilo.hayMando() ? "Detectado" : "No detectado (táctil automático)") + " · " + detLayout);
                nota(JuegoActivity.diagnosticarVibracion(c));
                restablecer();
                break;

            case 4:
                fila(Idioma.t(c, "Salud infinita (Modo Dios)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CHEAT_GOD));
                fila(Idioma.t(c, "Munición infinita"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CHEAT_AMMO));
                fila(Idioma.t(c, "Reloj congelado (Rango S)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CHEAT_TIMER));
                fila(Idioma.t(c, "Linterna potente (Sin oscuridad)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CHEAT_BRIGHT));
                fila(Idioma.t(c, "Desbloquear extras (Steam)"), Idioma.ta(c, "No", "Sí"), new PrefValor(c, PrefValor.CHEAT_UNLOCK));
                fila(Idioma.t(c, "Velocidad del juego"),
                        Idioma.ta(c, "0.5x (Lento)", "0.75x", "1x (Normal)", "1.25x", "1.5x", "2x (Turbo)"),
                        new PrefValor(c, PrefValor.CHEAT_SPEED));
                restablecer();
                break;

            default: {
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(Estilo.dp(this, 12), Estilo.dp(this, 6), Estilo.dp(this, 12), Estilo.dp(this, 6));

                TextView titulo = Estilo.texto(this, "Crow Country · Port Android · v" + version(), 15, Estilo.AMBAR, true);
                titulo.setGravity(Gravity.CENTER);
                box.addView(titulo);

                TextView orig = Estilo.texto(this,
                        Idioma.t(c, "Juego original desarrollado por SFB Games (Adam Vian & Tom Vian)\nMúsica original de Ockeroid"),
                        12.5f, Estilo.TEXTO, false);
                orig.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lpo = new LinearLayout.LayoutParams(-1, -2);
                lpo.topMargin = Estilo.dp(this, 4);
                box.addView(orig, lpo);

                int logoId = getResources().getIdentifier("logo_cerebrosolido", "drawable", getPackageName());
                if (logoId != 0) {
                    int altoPx = Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
                    int logoSide = Math.max(Estilo.dp(this, 110), Math.min(Estilo.dp(this, 175), Math.round(altoPx * 0.30f)));
                    ImageView logoView = new ImageView(this);
                    logoView.setImageResource(logoId);
                    logoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    LinearLayout.LayoutParams lplogo = new LinearLayout.LayoutParams(logoSide, logoSide);
                    lplogo.topMargin = Estilo.dp(this, 12);
                    lplogo.bottomMargin = Estilo.dp(this, 4);
                    box.addView(logoView, lplogo);
                }

                TextView autor = Estilo.texto(this, "@Cerebrosolido", 16, Estilo.AMBAR, true);
                autor.setShadowLayer(8, 0, 0, Estilo.CARMESI);
                autor.setGravity(Gravity.CENTER);
                box.addView(autor);

                TextView gracias = Estilo.texto(this,
                        Idioma.t(c, "Agradecimientos especiales a @Juanmote por su manuscrito de porteo en Unity"),
                        12.5f, Estilo.TEXTO, false);
                gracias.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lpgr = new LinearLayout.LayoutParams(-1, -2);
                lpgr.topMargin = Estilo.dp(this, 8);
                box.addView(gracias, lpgr);

                TextView legal = Estilo.texto(this,
                        Idioma.t(c, "Proyecto fan, no oficial.\nTodos los créditos y derechos pertenecen a sus respectivos autores.\nEsta versión no incluye material con copyright; requiere tu copia legal de PC."),
                        11.5f, Estilo.TENUE, false);
                legal.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lpleg = new LinearLayout.LayoutParams(-1, -2);
                lpleg.topMargin = Estilo.dp(this, 10);
                box.addView(legal, lpleg);

                filas.addView(box, new LinearLayout.LayoutParams(-1, -2));
                break;
            }
        }

        // Enfocar primer control de la sección; si no hay ninguno (Créditos), enfocar la pestaña ACTIVA.
        View focoInicial = null;
        for (int i = 0; i < filas.getChildCount(); i++) {
            View child = filas.getChildAt(i);
            if (child.isFocusable()) {
                focoInicial = child;
                break;
            }
        }
        if (focoInicial != null) {
            focoInicial.requestFocus();
        } else if (seccion >= 0 && seccion < pestanas.getChildCount()) {
            pestanas.getChildAt(seccion).requestFocus();
        }
    }

    private final class PrefValor implements Valor {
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
        static final int PAD_LAYOUT = 17;
        static final int VIBRATE = 18;
        static final int FPS_COUNTER = 19;
        static final int LANGUAGE = 20;
        static final int TOUCH_STYLE = 21;
        private final int[] FPS_VALS = { 30, 60, 120 };

        private final Context c;
        private final int tipo;

        PrefValor(Context c, int tipo) {
            this.c = c;
            this.tipo = tipo;
        }

        @Override public int leer() {
            switch (tipo) {
                case LANGUAGE: return Ajustes.language(c);
                case FPS_COUNTER: return Ajustes.fpsCounter(c) ? 1 : 0;
                case MUSICA: return Ajustes.musicaLanzador(c) ? 1 : 0;
                case ASPECT: return Math.max(0, Math.min(2, Ajustes.aspectMode(c)));
                case FPS: {
                    int cur = Ajustes.targetFps(c);
                    for (int i = 0; i < FPS_VALS.length; i++) if (FPS_VALS[i] == cur) return i;
                    return 1;
                }
                case NATIVE_FILTER: return Ajustes.nativeFilter(c) ? 1 : 0;
                case PAD_LAYOUT: return Math.max(0, Math.min(3, Ajustes.padLayout(c)));
                case VIBRATE: return Ajustes.vibracion(c) ? 1 : 0;
                case CRT: return Ajustes.crtFilter(c) ? 1 : 0;
                case DITHER: return Ajustes.psxDither(c) ? 1 : 0;
                case TOUCH: return Math.max(0, Math.min(2, Ajustes.touchMode(c)));
                case TOUCH_STYLE: return Ajustes.touchStyle(c);
                case UPSCALER: return Math.max(0, Math.min(4, Ajustes.upscaler(c)));
                case RES_SCALE: return Math.max(0, Math.min(4, Ajustes.resScale(c)));
                case SHARPNESS: return Math.max(0, Math.min(3, Ajustes.sharpness(c)));
                case VISUAL_FILTER: return Math.max(0, Math.min(8, Ajustes.visualFilter(c)));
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
                case LANGUAGE:
                    Ajustes.setLanguage(c, v);
                    uiHandler.post(OpcionesActivity.this::mostrar);
                    break;
                case FPS_COUNTER:
                    Ajustes.setFpsCounter(c, v == 1);
                    break;
                case MUSICA:
                    Ajustes.setMusicaLanzador(c, v == 1);
                    MusicaLanzador.actualizar(c);
                    refrescarNotaBso();
                    uiHandler.postDelayed(OpcionesActivity.this::refrescarNotaBso, 750L);
                    break;
                case ASPECT:
                    Ajustes.setAspectMode(c, v);
                    break;
                case FPS:
                    Ajustes.setTargetFps(c, FPS_VALS[v]);
                    break;
                case NATIVE_FILTER: {
                    boolean activar = (v == 1);
                    Ajustes.setNativeFilter(c, activar);
                    if (activar && (Ajustes.upscaler(c) > 0 || Ajustes.visualFilter(c) > 0)) {
                        Ajustes.setUpscaler(c, 0);
                        Ajustes.setVisualFilter(c, 0);
                        repintarFilas();
                        mostrarAviso(Idioma.t(c, "⚠ Se ha desactivado la mejora de nitidez / filtro visual.\nNo se pueden usar a la vez con el filtro original del juego."));
                    }
                    break;
                }
                case PAD_LAYOUT:
                    Ajustes.setPadLayout(c, v);
                    break;
                case VIBRATE:
                    Ajustes.setVibracion(c, v == 1);
                    if (v == 1) JuegoActivity.probarVibracion(c);
                    break;
                case CRT:
                    Ajustes.setCrtFilter(c, v == 1);
                    if (!Ajustes.nativeFilter(c)) {
                        mostrarAviso(Idioma.t(c, "ℹ Este subfiltro solo actúa con «Filtro original del juego» activado."));
                    }
                    break;
                case DITHER:
                    Ajustes.setPsxDither(c, v == 1);
                    if (!Ajustes.nativeFilter(c)) {
                        mostrarAviso(Idioma.t(c, "ℹ Este subfiltro solo actúa con «Filtro original del juego» activado."));
                    }
                    break;
                case TOUCH:
                    Ajustes.setTouchMode(c, v);
                    actualizarBtnVolver();
                    break;
                case TOUCH_STYLE:
                    Ajustes.setTouchStyle(c, v);
                    break;
                case UPSCALER:
                    Ajustes.setUpscaler(c, v);
                    if (v > 0 && Ajustes.nativeFilter(c)) {
                        Ajustes.setNativeFilter(c, false);
                        repintarFilas();
                        mostrarAviso(Idioma.t(c, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden tener activos a la vez con las mejoras de nitidez."));
                    }
                    break;
                case RES_SCALE:
                    Ajustes.setResScale(c, v);
                    break;
                case SHARPNESS:
                    Ajustes.setSharpness(c, v);
                    if (Ajustes.upscaler(c) > 0 && Ajustes.nativeFilter(c)) {
                        Ajustes.setNativeFilter(c, false);
                        repintarFilas();
                        mostrarAviso(Idioma.t(c, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden tener activos a la vez con las mejoras de nitidez."));
                    }
                    break;
                case VISUAL_FILTER:
                    Ajustes.setVisualFilter(c, v);
                    if (v > 0 && Ajustes.nativeFilter(c)) {
                        Ajustes.setNativeFilter(c, false);
                        repintarFilas();
                        mostrarAviso(Idioma.t(c, "⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden tener activos a la vez con los filtros visuales."));
                    }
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
        f.setPadding(Estilo.dp(this, 24), Estilo.dp(this, 11), Estilo.dp(this, 24), Estilo.dp(this, 11));
        f.setBackground(Estilo.fila(this));
        TextView t = Estilo.texto(this, nombre, 14.5f, Estilo.TEXTO, false);
        t.setShadowLayer(3, 0, 1, Color.argb(200, 0, 0, 0));
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView v = Estilo.texto(this, "", 14.5f, Estilo.CIAN, true);
        v.setShadowLayer(3, 0, 1, Color.argb(200, 0, 0, 0));
        f.addView(v);
        final Runnable pintar = () -> {
            int idx = Math.max(0, Math.min(textos.length - 1, valor.leer()));
            v.setText("◀  " + textos[idx] + "  ▶");
        };
        pintar.run();
        f.setTag(new Object[] { textos, valor, pintar });
        f.setOnClickListener(view -> cambiar(view, 1));
        Estilo.foco(f, 6, () -> desplazar.centrarSuave(f));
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

    private TextView nota(String texto) {
        TextView t = Estilo.texto(this, texto, 12.2f, Estilo.TENUE, false);
        t.setPadding(Estilo.dp(this, 18), Estilo.dp(this, 2), Estilo.dp(this, 18), Estilo.dp(this, 7));
        filas.addView(t);
        return t;
    }

    private void abrirSelectorBso() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_BSO);
        } catch (Exception e) {
            mostrarAviso("Error: " + e.getMessage());
        }
    }

    private String extensionDesdeUri(Uri uri) {
        String name = "";
        try (Cursor cur = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) {
                name = cur.getString(0);
            }
        } catch (Exception ignored) {}
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".ogg")) return ".ogg";
        if (lower.endsWith(".wav")) return ".wav";
        if (lower.endsWith(".m4a")) return ".m4a";
        if (lower.endsWith(".flac")) return ".flac";
        String mime = getContentResolver().getType(uri);
        if (mime != null) {
            String ml = mime.toLowerCase(Locale.ROOT);
            if (ml.contains("ogg")) return ".ogg";
            if (ml.contains("wav")) return ".wav";
            if (ml.contains("mp4") || ml.contains("m4a") || ml.contains("aac")) return ".m4a";
            if (ml.contains("flac")) return ".flac";
        }
        return ".mp3";
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_BSO || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            File bsoDir = Ajustes.carpetaBso(this);
            if (!bsoDir.exists()) bsoDir.mkdirs();
            File tmp = new File(bsoDir, "bso_tema.tmp");
            byte[] buf = new byte[32 * 1024];
            long total = 0L;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(tmp)) {
                if (in == null) throw new java.io.IOException("No se pudo abrir el audio");
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    total += n;
                }
            }
            if (total <= 4096L) {
                tmp.delete();
                mostrarAviso("Error: archivo demasiado pequeño");
                return;
            }
            String ext = extensionDesdeUri(uri);
            MusicaLanzador.parar();
            File[] prev = bsoDir.listFiles();
            if (prev != null) {
                for (File f : prev) {
                    if (f.isFile() && !f.equals(tmp)) f.delete();
                }
            }
            File dst = new File(bsoDir, "bso_tema" + ext);
            if (!tmp.renameTo(dst)) {
                tmp.delete();
                mostrarAviso("Error: no se pudo guardar bso_tema" + ext);
                return;
            }
            Ajustes.setMusicaLanzador(this, true);
            MusicaLanzador.recargar(this);
            repintarFilas();
            refrescarNotaBso();
            uiHandler.postDelayed(this::refrescarNotaBso, 750L);
            mostrarAviso(Idioma.t(this, "✓ Música del lanzador actualizada"));
        } catch (Exception e) {
            mostrarAviso("Error: " + e.getMessage());
        }
    }

    private void restablecer() {
        Button b = Estilo.boton(this, Idioma.t(this, "Restablecer esta sección"), false);
        Estilo.foco(b, 8, () -> desplazar.centrarSuave(b));
        b.setOnClickListener(v -> {
            AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(Idioma.t(this, "Restablecer esta sección"))
                    .setPositiveButton(Idioma.t(this, "Restablecer"), (d, w) -> {
                        Ajustes.recargarDesdeArchivo(this);
                        SharedPreferences.Editor e = Ajustes.prefs(this).edit();
                        switch (seccion) {
                            case 1:
                                e.remove(Ajustes.K_LANGUAGE)
                                 .remove(Ajustes.K_FPS_COUNTER)
                                 .remove(Ajustes.K_MUSICA);
                                break;
                            case 2:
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
                            case 3:
                                e.remove(Ajustes.K_TOUCH_MODE)
                                 .remove(Ajustes.K_TOUCH_LAYOUT_169)
                                 .remove(Ajustes.K_TOUCH_LAYOUT_43)
                                 .remove(Ajustes.K_TOUCH_SCALE)
                                 .remove(Ajustes.K_TOUCH_STYLE)
                                 .remove(Ajustes.K_TOUCH_MAP)
                                 .remove(Ajustes.K_TOUCH_XBOX_169)
                                 .remove(Ajustes.K_TOUCH_XBOX_43)
                                 .remove(Ajustes.K_TOUCH_XBOX_MAP)
                                 .remove(Ajustes.K_PAD_LAYOUT)
                                 .remove(Ajustes.K_VIBRATE);
                                break;
                            case 4:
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
                        mostrarAviso(Idioma.t(this, "✓ Ajustes restablecidos"));
                    })
                    .setNegativeButton(Idioma.t(this, "Cancelar"), null)
                    .create();
            dlg.setOnDismissListener(d -> Estilo.pantallaCompleta(this));
            dlg.show();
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
        boolean primerPulso = abajo && e.getRepeatCount() == 0;
        View foco = getCurrentFocus();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
            if (primerPulso) {
                seccion = (seccion + (k == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : SECCIONES.length - 1)) % SECCIONES.length;
                mostrar();
            }
            return true;
        }
        if ((k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)
                && foco != null && foco.getTag() instanceof Object[]) {
            if (primerPulso) cambiar(foco, k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled() && foco != null) foco.performClick();
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) finish();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private final Runnable refrescarBsoPeriodico = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (seccion == SEC_SISTEMA && notaBso != null) {
                refrescarNotaBso();
            }
            uiHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onStart() {
        super.onStart();
        MusicaLanzador.entrar(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ajustes.recargarDesdeArchivo(this);
        actualizarBtnVolver();
        if (filas != null) repintarFilas();
        MusicaLanzador.asegurar(this);
        uiHandler.removeCallbacks(refrescarBsoPeriodico);
        uiHandler.postDelayed(refrescarBsoPeriodico, 750L);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(refrescarBsoPeriodico);
        super.onPause();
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
