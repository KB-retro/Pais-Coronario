package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Pantalla principal del lanzador de Crow Country (diseño 1:1 Ferrari-Chic / OutRun,
 *  adaptado a 16:9 y 4:3, mando y táctil, importación directa de .zip sin descomprimir). */
public final class LanzadorActivity extends Activity {
    private static final int REQ_ZIP = 1001;
    private static final int REQ_DIR = 1002;
    private static final String[] ICONOS = {
        "icono_jugar", "icono_continuar", "icono_opciones",
        "icono_graficos", "icono_backup", "icono_salir"
    };
    private static final String[] NOMBRES = {
        "Jugar", "Inicio rápido", "Opciones",
        "Calidad gráfica", "Backup de partidas", "Salir"
    };

    private TextView estado;
    private final ImageButton[] botones = new ImageButton[ICONOS.length];
    private final Estilo.MarcoIconoLanzadorDrawable[] marcos = new Estilo.MarcoIconoLanzadorDrawable[ICONOS.length];
    private FrameLayout raiz, overlaySalir;
    private android.widget.Button btnSalirNo, btnSalirSi;
    private TextView txtSalirTitulo, txtSalirMsg, txtSalirAyuda;
    private ImageView fondo;
    private FondoVivoView fondoVivo;
    private boolean esCuadrado;
    private boolean jugarTrasImportar;
    private boolean inicioRapidoTrasImportar;
    private volatile boolean importando;
    private static boolean haIniciado;
    private static int ultimo;

    private FrameLayout overlayIntro;
    private TextureView introVideoView;
    private MediaPlayer introPlayer;
    private Surface introSurface;
    private boolean introActiva;
    private boolean introSaltable;
    private boolean esperandoPostIntro;
    private boolean actividadVisible;
    private boolean bsoAutoRecuperado;
    private TextView avisoBso;
    private int introRawId;
    private int introVideoW = 1280;
    private int introVideoH = 720;
    private final Handler introHandler = new Handler(Looper.getMainLooper());
    private final Runnable introTimeout = () -> cerrarIntro(false);
    private final Runnable arrancarBsoPostIntro = () -> {
        esperandoPostIntro = false;
        if (actividadVisible && !isFinishing() && !isDestroyed() && !introActiva) {
            MusicaLanzador.entrar(LanzadorActivity.this);
            intentarRecuperarBsoSiFalta();
            introHandler.postDelayed(this::actualizarAvisoBso, 1200L);
        }
    };
    private final Runnable verificarBsoLauncher = this::actualizarAvisoBso;

    /** Efectos atmosféricos sutiles sobre el fondo real del lanzador:
     *  parpadeo cálido en las lámparas/linterna reales y algún cuervo lejano ocasional. */
    private static final class FondoVivoView extends View {
        private final boolean esCuadrado;
        private final float srcW = 2000f;
        private final float srcH;
        // { normX, normY, radiusNorm, phase, maxAlpha, esLinterna }
        private final float[][] luces;
        private final Paint luzPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cuervoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path cuervoPath = new Path();
        private final Random rng = new Random();
        private boolean activo;
        private long inicioMs;
        private long ultimoFrameMs;

        // Cuervo lejano ocasional (hasta 2 en pareja)
        private boolean cuervoActivo;
        private int numCuervos = 1;
        private float crowStartSec;
        private float crowDurSec;
        private float crowYNorm;
        private boolean crowLeftToRight;
        private float crowScaleDp;
        private float nextCrowSec;

        // Ambiente: niebla, ascuas, llovizna, relámpagos y ojo del cuervo gigante
        private final Paint nieblaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint puntoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lluviaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[][] ascuas = new float[36][4];  // x, fase, velocidad, tamaño
        private final float[][] gotas = new float[70][3];   // x, fase, velocidad
        private final float[] lineas = new float[70 * 4];
        private float rayoSec = 8f;

        private void iniciarAmbiente() {
            nieblaPaint.setShader(new RadialGradient(0f, 0f, 1f,
                    new int[] { Color.argb(70, 170, 190, 200), Color.argb(30, 170, 190, 200), Color.argb(0, 170, 190, 200) },
                    new float[] { 0f, 0.55f, 1f }, Shader.TileMode.CLAMP));
            lluviaPaint.setColor(Color.argb(45, 190, 210, 230));
            lluviaPaint.setStrokeWidth(Estilo.dp(getContext(), 1));
            for (float[] a : ascuas) {
                a[0] = 0.60f + rng.nextFloat() * 0.38f;
                a[1] = rng.nextFloat();
                a[2] = 0.05f + rng.nextFloat() * 0.09f;
                a[3] = 0.8f + rng.nextFloat() * 1.6f;
            }
            for (float[] g : gotas) {
                g[0] = rng.nextFloat() * 1.1f;
                g[1] = rng.nextFloat();
                g[2] = 0.9f + rng.nextFloat() * 0.7f;
            }
        }

        private void dibujarAmbiente(Canvas canvas, float t, int vw, int vh,
                                     float offX, float offY, float drawW, float drawH) {
            // Niebla baja en dos sentidos
            for (int i = 0; i < 6; i++) {
                float v = (i % 2 == 0 ? 0.018f : -0.012f) * (1f + i * 0.12f);
                float p = (i / 6f + t * v) % 1f;
                if (p < 0f) p += 1f;
                canvas.save();
                canvas.translate((p * 1.6f - 0.3f) * vw,
                        offY + drawH * ((esCuadrado ? 0.73f : 0.69f) + 0.035f * (i % 3)));
                canvas.scale(vw * 0.28f, vh * 0.09f);
                canvas.drawCircle(0f, 0f, 1f, nieblaPaint);
                canvas.restore();
            }

            // Ojo del cuervo gigante: latido lento
            float ojoX = offX + drawW * 0.822f;
            float ojoY = offY + drawH * (esCuadrado ? 0.425f : 0.294f);
            float latido = (float) Math.pow(0.5 + 0.5 * Math.sin(t * 0.9), 3);
            for (int k = 3; k >= 1; k--) {
                puntoPaint.setColor(Color.argb(Math.round(latido * 110f / k), 255, 214, 120));
                canvas.drawCircle(ojoX, ojoY, drawW * 0.006f * k, puntoPaint);
            }

            // Ascuas que suben junto a la valla
            float unidad = Estilo.dp(getContext(), 1);
            for (float[] a : ascuas) {
                float p = (a[1] + t * a[2]) % 1f;
                float x = offX + drawW * a[0] + (float) Math.sin(t * 1.7f + a[1] * 20f) * unidad * 9f;
                float y = offY + drawH * (0.92f - p * 0.55f);
                int alfa = Math.round(210f * (float) Math.sin(Math.PI * p));
                puntoPaint.setColor(Color.argb(Math.max(0, alfa), 255, 150, 50));
                canvas.drawCircle(x, y, a[3] * unidad, puntoPaint);
            }

            // Llovizna
            for (int i = 0; i < gotas.length; i++) {
                float[] g = gotas[i];
                float p = (g[1] + t * g[2]) % 1f;
                float x = (g[0] - p * 0.08f) * vw;
                float y = p * vh * 1.05f - vh * 0.05f;
                lineas[i * 4] = x;
                lineas[i * 4 + 1] = y;
                lineas[i * 4 + 2] = x - vw * 0.004f;
                lineas[i * 4 + 3] = y + vh * 0.035f;
            }
            canvas.drawLines(lineas, lluviaPaint);

            // Relámpago suave cada 14-28 s (un solo destello)
            float d = t - rayoSec;
            if (d >= 0f) {
                if (d < 0.5f) {
                    canvas.drawColor(Color.argb(Math.round(55f * (1f - d / 0.5f)), 190, 205, 240));
                } else {
                    rayoSec = t + 14f + rng.nextFloat() * 14f;
                }
            }
        }

        FondoVivoView(android.content.Context c, boolean esCuadrado) {
            super(c);
            this.esCuadrado = esCuadrado;
            this.srcH = esCuadrado ? 1500f : 1125f;
            if (esCuadrado) {
                this.luces = new float[][] {
                    { 0.123f, 0.610f, 0.068f, 0.0f, 52f, 0f },
                    { 0.237f, 0.620f, 0.064f, 1.9f, 50f, 0f },
                    { 0.395f, 0.588f, 0.048f, 3.7f, 44f, 0f },
                    { 0.600f, 0.620f, 0.055f, 0.8f, 26f, 1f }
                };
            } else {
                this.luces = new float[][] {
                    { 0.114f, 0.539f, 0.068f, 0.0f, 52f, 0f },
                    { 0.243f, 0.541f, 0.064f, 1.9f, 50f, 0f },
                    { 0.390f, 0.493f, 0.048f, 3.7f, 44f, 0f },
                    { 0.590f, 0.541f, 0.055f, 0.8f, 26f, 1f }
                };
            }
            cuervoPaint.setStyle(Paint.Style.FILL);
            iniciarAmbiente();
            setClickable(false);
            setFocusable(false);
            inicioMs = SystemClock.uptimeMillis();
            nextCrowSec = 4.5f + rng.nextFloat() * 5.0f;
        }

        void iniciar() {
            if (!activo) {
                activo = true;
                ultimoFrameMs = 0L;
                postInvalidateOnAnimation();
            }
        }

        void detener() {
            activo = false;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int vw = getWidth();
            int vh = getHeight();
            if (vw <= 0 || vh <= 0) return;

            long now = SystemClock.uptimeMillis();
            float t = (now - inicioMs) * 0.001f;

            // Mapeo exacto CENTER_CROP de ImageView
            float scale = Math.max(vw / srcW, vh / srcH);
            float drawW = srcW * scale;
            float drawH = srcH * scale;
            float offX = (vw - drawW) * 0.5f;
            float offY = (vh - drawH) * 0.5f;

            dibujarAmbiente(canvas, t, vw, vh, offX, offY, drawW, drawH);

            // 1) Parpadeo suave en lámparas de fuego y respiración sutil en linterna
            for (int i = 0; i < luces.length; i++) {
                float[] l = luces[i];
                float cx = offX + l[0] * drawW;
                float cy = offY + l[1] * drawH;
                float r = Math.max(12f, l[2] * drawW);
                float ph = l[3];
                float maxA = l[4];
                boolean esLinterna = l[5] > 0.5f;
                float mod;
                if (esLinterna) {
                    mod = 0.65f + 0.35f * (float) Math.sin(t * 1.4f + ph);
                } else {
                    mod = 0.55f
                            + 0.25f * (float) Math.sin(t * 5.3f + ph)
                            + 0.14f * (float) Math.sin(t * 11.7f + ph * 2.0f)
                            + 0.06f * (float) Math.sin(t * 23.1f + ph * 0.7f);
                }
                int a = Math.max(0, Math.min(255, Math.round(maxA * mod)));
                if (a <= 2) continue;
                int coreColor = esLinterna ? Color.argb(a, 255, 244, 210) : Color.argb(a, 255, 186, 78);
                int midColor = esLinterna ? Color.argb(a / 3, 255, 232, 180) : Color.argb(a / 2, 236, 118, 34);
                luzPaint.setShader(new RadialGradient(
                        cx, cy, r,
                        new int[] { coreColor, midColor, Color.argb(0, 220, 90, 20) },
                        new float[] { 0f, 0.45f, 1f },
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, luzPaint);
            }

            // 2) Silueta ocasional de cuervo lejano cruzando el cielo nocturno
            if (!cuervoActivo && t >= nextCrowSec) {
                cuervoActivo = true;
                crowStartSec = t;
                crowDurSec = 6.0f + rng.nextFloat() * 3.0f;
                crowYNorm = 0.14f + rng.nextFloat() * 0.20f;
                crowLeftToRight = rng.nextBoolean();
                crowScaleDp = 16f + rng.nextFloat() * 8f;
                numCuervos = (rng.nextInt(4) == 0) ? 2 : 1;
            }
            if (cuervoActivo) {
                float p = (t - crowStartSec) / crowDurSec;
                if (p >= 1f) {
                    cuervoActivo = false;
                    nextCrowSec = t + 9.0f + rng.nextFloat() * 6.0f;
                } else {
                    float edgeFade = Math.min(1f, Math.min(p / 0.14f, (1f - p) / 0.14f));
                    int alpha = Math.round(165f * edgeFade);
                    cuervoPaint.setColor(Color.argb(alpha, 10, 12, 16));
                    float dir = crowLeftToRight ? 1f : -1f;
                    for (int ci = 0; ci < numCuervos; ci++) {
                        float delay = ci * 0.11f;
                        float cp = p - delay;
                        if (cp < 0f || cp > 1f) continue;
                        float x = crowLeftToRight
                                ? (-0.06f + cp * 1.12f) * vw
                                : (1.06f - cp * 1.12f) * vw;
                        float bob = (float) Math.sin(t * 2.2f + ci * 1.7f) * Estilo.dp(getContext(), 6);
                        float y = (crowYNorm + ci * 0.045f) * vh + bob;
                        float span = Estilo.dp(getContext(), crowScaleDp * (ci == 0 ? 1f : 0.78f));
                        // Aleteo suave con pequeñas pausas de planeo
                        float phase = (t * 7.5f + ci * 2.3f);
                        float flap = (Math.sin(phase * 0.28f) > -0.35f) ? (float) Math.sin(phase) : 0.15f;
                        dibujarCuervo(canvas, x, y, span, dir, flap);
                    }
                }
            }

            if (activo) {
                if (now - ultimoFrameMs >= 30L) {
                    ultimoFrameMs = now;
                    postInvalidateOnAnimation();
                } else {
                    postInvalidateDelayed(33L);
                }
            }
        }

        private void dibujarCuervo(Canvas canvas, float cx, float cy, float span, float dir, float flap) {
            float half = span * 0.5f;
            float wingY = -flap * span * 0.30f;
            float bodyH = span * 0.13f;
            cuervoPath.reset();
            // Cuerpo central y dos alas estilizadas con curvas suaves
            cuervoPath.moveTo(cx - dir * half * 0.22f, cy + bodyH * 0.2f);
            cuervoPath.quadTo(cx - half * 0.55f, cy + wingY - bodyH * 0.9f, cx - half, cy + wingY * 1.15f);
            cuervoPath.quadTo(cx - half * 0.52f, cy + wingY * 0.35f + bodyH * 0.25f, cx, cy + bodyH * 0.65f);
            cuervoPath.quadTo(cx + half * 0.52f, cy + wingY * 0.35f + bodyH * 0.25f, cx + half, cy + wingY * 1.15f);
            cuervoPath.quadTo(cx + half * 0.55f, cy + wingY - bodyH * 0.9f, cx + dir * half * 0.22f, cy + bodyH * 0.2f);
            cuervoPath.quadTo(cx, cy - bodyH * 0.55f, cx - dir * half * 0.22f, cy + bodyH * 0.2f);
            cuervoPath.close();
            canvas.drawPath(cuervoPath, cuervoPaint);
        }
    }

    private static final class ConteoInputStream extends FilterInputStream {
        long leidos;
        ConteoInputStream(InputStream in) { super(in); }
        @Override public int read() throws IOException {
            int b = super.read();
            if (b >= 0) leidos++;
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) leidos += n;
            return n;
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        if (getIntent().getBooleanExtra("salir_app", false)) {
            finishAndRemoveTask();
            return;
        }
        Ajustes.sincronizarArchivo(this);

        final boolean esArranqueApp = !haIniciado;
        if (!haIniciado) {
            haIniciado = true;
            ultimo = (leerUltimoGuardadoEtiqueta() != null) ? 1 : 0;
        }

        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);
        raiz.setClipChildren(false);
        raiz.setClipToPadding(false);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int ancho = Math.max(dm.widthPixels, dm.heightPixels);
        int alto = Math.min(dm.widthPixels, dm.heightPixels);
        esCuadrado = Estilo.esPantallaCuadrada(this);

        fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = Estilo.fondoPantalla(this);
        if (bgId != 0) fondo.setImageResource(bgId);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        fondoVivo = new FondoVivoView(this, esCuadrado);
        raiz.addView(fondoVivo, new FrameLayout.LayoutParams(-1, -1));

        // Degradado inferior para resaltar iconos y etiqueta.
        View sombra = new View(this);
        sombra.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { Color.argb(225, 8, 10, 16), Color.argb(0, 8, 10, 16) }));
        raiz.addView(sombra, new FrameLayout.LayoutParams(-1, Math.round(alto * 0.42f), Gravity.BOTTOM));

        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER);
        fila.setClipChildren(false);
        fila.setClipToPadding(false);
        fila.setPadding(0, Estilo.dp(this, 14), 0, Estilo.dp(this, 8));

        int lado = Math.min(Estilo.dp(this, 68), Math.round(alto * 0.165f));
        lado = Math.min(lado, Math.round(ancho * 0.90f / ICONOS.length) - Estilo.dp(this, 18));
        lado = Math.max(lado, Estilo.dp(this, 40));
        int slotLado = lado + Estilo.dp(this, 12);
        int iconPad = Estilo.dp(this, 7);

        for (int i = 0; i < ICONOS.length; i++) {
            final int n = i;
            final FrameLayout slot = new FrameLayout(this);
            slot.setClipChildren(false);
            slot.setClipToPadding(false);
            final Estilo.MarcoIconoLanzadorDrawable marco = new Estilo.MarcoIconoLanzadorDrawable(this);
            slot.setBackground(marco);
            marcos[i] = marco;

            ImageButton boton = new ImageButton(this);
            int iconId = recurso(ICONOS[i]);
            if (iconId != 0) boton.setImageResource(iconId);
            boton.setScaleType(ImageView.ScaleType.FIT_CENTER);
            boton.setBackground(null);
            boton.setPadding(iconPad, iconPad, iconPad, iconPad);
            boton.setContentDescription(NOMBRES[i]);
            boton.setFocusable(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                boton.setDefaultFocusHighlightEnabled(false);
            }
            boton.setAlpha(0.74f);
            boton.setOnFocusChangeListener((v, tiene) -> {
                marco.setSeleccionado(tiene);
                slot.animate()
                        .translationY(tiene ? -Estilo.dp(this, 4) : 0f)
                        .scaleX(tiene ? 1.07f : 1f)
                        .scaleY(tiene ? 1.07f : 1f)
                        .setDuration(130)
                        .start();
                v.setAlpha(tiene ? 1f : 0.74f);
                if (tiene) {
                    ultimo = n;
                    actualizarEtiquetaEstado(n);
                }
            });
            boton.setOnClickListener(v -> pulsar(n));
            slot.addView(boton, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(slotLado, slotLado);
            lp.setMargins(Estilo.dp(this, 5), 0, Estilo.dp(this, 5), 0);
            fila.addView(slot, lp);
            botones[i] = boton;
        }

        LinearLayout abajo = new LinearLayout(this);
        abajo.setOrientation(LinearLayout.VERTICAL);
        abajo.setGravity(Gravity.CENTER_HORIZONTAL);
        abajo.setClipChildren(false);
        abajo.setClipToPadding(false);

        if (ultimo < 0 || ultimo >= NOMBRES.length) ultimo = 0;
        estado = Estilo.texto(this, NOMBRES[ultimo], 18, Estilo.TEXTO, true);
        estado.setShadowLayer(8, 0, 0, Estilo.CARMESI);
        estado.setGravity(Gravity.CENTER);
        actualizarEtiquetaEstado(ultimo);

        abajo.addView(fila);
        abajo.addView(estado, new LinearLayout.LayoutParams(-2, -2));

        FrameLayout.LayoutParams lpAbajo = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lpAbajo.bottomMargin = Estilo.dp(this, 14);
        raiz.addView(abajo, lpAbajo);

        construirDialogoSalir();

        avisoBso = Estilo.texto(this, "", 11.5f, Estilo.AMBAR, true);
        GradientDrawable bgBso = Estilo.fondo(this, Color.argb(215, 28, 16, 12), 14);
        bgBso.setStroke(Estilo.dp(this, 1), Color.argb(180, 240, 168, 64));
        avisoBso.setBackground(bgBso);
        avisoBso.setPadding(Estilo.dp(this, 12), Estilo.dp(this, 5), Estilo.dp(this, 12), Estilo.dp(this, 5));
        avisoBso.setGravity(Gravity.CENTER);
        avisoBso.setFocusable(false);
        avisoBso.setVisibility(View.GONE);
        avisoBso.setOnClickListener(v -> startActivity(
                new Intent(this, OpcionesActivity.class).putExtra(OpcionesActivity.SECCION, OpcionesActivity.SEC_SISTEMA)));
        FrameLayout.LayoutParams lpBso = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lpBso.topMargin = Estilo.dp(this, 12);
        raiz.addView(avisoBso, lpBso);

        setContentView(raiz);
        Estilo.pantallaCompleta(this);

        boolean desdeJuego = getIntent().getBooleanExtra("desde_juego", false);
        boolean importarIntent = getIntent().getBooleanExtra("importar_datos", false);
        int rawIntro = (b == null && !desdeJuego && !importarIntent)
                ? getResources().getIdentifier("intro_productora", "raw", getPackageName())
                : 0;
        if (rawIntro != 0) {
            iniciarIntroVideo(rawIntro);
        } else {
            botones[ultimo].requestFocus();
            intentarRecuperarBsoSiFalta();
            introHandler.postDelayed(verificarBsoLauncher, 1200L);
            if (importarIntent) {
                raiz.post(() -> mostrarDialogoImportar(false));
            }
        }
    }

    private void actualizarEtiquetaEstado(int idx) {
        if (estado == null) return;
        if (idx == 1) {
            String ult = leerUltimoGuardadoEtiqueta();
            estado.setText(ult != null
                    ? (Idioma.t(this, "Inicio rápido") + " · " + ult)
                    : Idioma.t(this, "Inicio rápido (sin partidas)"));
        } else if (idx >= 0 && idx < NOMBRES.length) {
            estado.setText(Idioma.t(this, NOMBRES[idx]));
        }
    }

    /** Devuelve la etiqueta del último punto guardado o null si no existe ninguna partida. */
    private String leerUltimoGuardadoEtiqueta() {
        File savesDir = Ajustes.carpetaSaves(this);
        File metaFile = new File(savesDir, "slots_meta.properties");
        if (metaFile.isFile()) {
            Properties props = new Properties();
            try (FileInputStream in = new FileInputStream(metaFile)) {
                props.load(in);
                String latestName = props.getProperty("latest.name", "").trim();
                String latestSlot = props.getProperty("latest.slot", "").trim();
                if (!latestSlot.isEmpty()) {
                    File sav = new File(savesDir, "save" + latestSlot + ".sav");
                    if (sav.isFile() && sav.length() > 0) {
                        return latestName.isEmpty() ? Idioma.t(this, "Último guardado") : latestName;
                    }
                }
            } catch (IOException ignored) {}
        }
        // Fallback comprobando save1.sav..save4.sav
        long latestMod = 0L;
        int bestSlot = -1;
        for (int s = 1; s <= 4; s++) {
            File f = new File(savesDir, "save" + s + ".sav");
            if (f.isFile() && f.length() > 0 && f.lastModified() >= latestMod) {
                latestMod = f.lastModified();
                bestSlot = s;
            }
        }
        if (bestSlot == 4) return Idioma.t(this, "Guardado rápido");
        if (bestSlot > 0) return Idioma.t(this, "Ranura") + " " + bestSlot;
        return null;
    }

    private int recurso(String nombre) {
        return getResources().getIdentifier(nombre, "drawable", getPackageName());
    }

    private void pulsar(int n) {
        ultimo = n;
        switch (n) {
            case 0:
                jugar(false);
                break;
            case 1:
                jugar(true);
                break;
            case 2:
                startActivity(new Intent(this, OpcionesActivity.class));
                break;
            case 3:
                startActivity(new Intent(this, OpcionesActivity.class).putExtra(OpcionesActivity.SECCION, OpcionesActivity.SEC_IMAGEN));
                break;
            case 4:
                startActivity(new Intent(this, BackupActivity.class));
                break;
            default:
                mostrarDialogoSalir();
                break;
        }
    }

    private void construirDialogoSalir() {
        overlaySalir = new FrameLayout(this);
        overlaySalir.setBackgroundColor(Color.argb(185, 6, 8, 14));
        overlaySalir.setVisibility(View.GONE);
        overlaySalir.setClickable(true);
        overlaySalir.setFocusable(false);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(Estilo.panel(this));
        panel.setPadding(Estilo.dp(this, 30), Estilo.dp(this, 24), Estilo.dp(this, 30), Estilo.dp(this, 22));

        txtSalirTitulo = Estilo.texto(this, Idioma.t(this, "¿Quieres salir?"), 19, Estilo.AMBAR, true);
        txtSalirTitulo.setShadowLayer(6, 0, 0, Estilo.CARMESI);
        txtSalirTitulo.setGravity(Gravity.CENTER);
        panel.addView(txtSalirTitulo);

        txtSalirMsg = Estilo.texto(this, Idioma.t(this, "Se cerrará el lanzador de Crow Country."), 13, Estilo.TENUE, false);
        txtSalirMsg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpm = new LinearLayout.LayoutParams(-2, -2);
        lpm.topMargin = Estilo.dp(this, 6);
        lpm.bottomMargin = Estilo.dp(this, 18);
        panel.addView(txtSalirMsg, lpm);

        LinearLayout filaBotones = new LinearLayout(this);
        filaBotones.setOrientation(LinearLayout.HORIZONTAL);
        filaBotones.setGravity(Gravity.CENTER);
        filaBotones.setClipChildren(false);
        filaBotones.setClipToPadding(false);

        btnSalirNo = Estilo.boton(this, Idioma.t(this, "No"), false);
        btnSalirNo.setMinWidth(Estilo.dp(this, 108));
        btnSalirNo.setOnClickListener(v -> cerrarDialogoSalir());

        btnSalirSi = Estilo.boton(this, Idioma.t(this, "Sí"), true);
        btnSalirSi.setMinWidth(Estilo.dp(this, 108));
        btnSalirSi.setOnClickListener(v -> {
            MusicaLanzador.parar();
            finishAndRemoveTask();
        });

        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(-2, -2);
        bp1.rightMargin = Estilo.dp(this, 12);
        filaBotones.addView(btnSalirNo, bp1);
        filaBotones.addView(btnSalirSi, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(filaBotones);

        txtSalirAyuda = Estilo.texto(this, Idioma.t(this, "◀ ▶ elegir  ·  Ⓐ confirmar  ·  Ⓑ cancelar"), 11, Estilo.TENUE, false);
        txtSalirAyuda.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(-2, -2);
        lpa.topMargin = Estilo.dp(this, 14);
        panel.addView(txtSalirAyuda, lpa);

        overlaySalir.addView(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        raiz.addView(overlaySalir, new FrameLayout.LayoutParams(-1, -1));
    }

    private void mostrarDialogoSalir() {
        if (overlaySalir == null || overlaySalir.getVisibility() == View.VISIBLE) return;
        overlaySalir.setAlpha(0f);
        overlaySalir.setVisibility(View.VISIBLE);
        overlaySalir.bringToFront();
        overlaySalir.animate().alpha(1f).setDuration(140).start();
        if (btnSalirNo != null) btnSalirNo.requestFocus();
    }

    private void cerrarDialogoSalir() {
        if (overlaySalir == null || overlaySalir.getVisibility() != View.VISIBLE) return;
        overlaySalir.setVisibility(View.GONE);
        if (botones[ultimo] != null) botones[ultimo].requestFocus();
        Estilo.pantallaCompleta(this);
    }

    // ------------------------------------------------------------------ intro productora

    private void iniciarIntroVideo(int rawId) {
        introActiva = true;
        introSaltable = Ajustes.introVista(this);
        introRawId = rawId;

        overlayIntro = new FrameLayout(this);
        overlayIntro.setBackgroundColor(Color.BLACK);
        overlayIntro.setClickable(true);
        overlayIntro.setFocusable(false);

        introVideoView = new TextureView(this);
        introVideoView.setOpaque(true);
        introVideoView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
                arrancarReproductorIntro(st);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
                ajustarTamanoVideoIntro(introVideoW, introVideoH);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                liberarReproductorIntro();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });

        overlayIntro.addView(introVideoView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        overlayIntro.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) ->
                ajustarTamanoVideoIntro(introVideoW, introVideoH));

        if (introSaltable) {
            TextView saltar = Estilo.texto(this, Idioma.t(this, "Ⓑ Saltar"), 12, Estilo.TEXTO, true);
            GradientDrawable bg = Estilo.fondo(this, Color.argb(170, 10, 12, 18), 14);
            bg.setStroke(Estilo.dp(this, 1), Color.argb(110, 240, 168, 64));
            saltar.setBackground(bg);
            saltar.setPadding(Estilo.dp(this, 12), Estilo.dp(this, 5), Estilo.dp(this, 12), Estilo.dp(this, 5));
            saltar.setOnClickListener(v -> cerrarIntro(false));
            FrameLayout.LayoutParams lpSaltar = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            lpSaltar.rightMargin = Estilo.dp(this, 16);
            lpSaltar.bottomMargin = Estilo.dp(this, 14);
            overlayIntro.addView(saltar, lpSaltar);
        }

        raiz.addView(overlayIntro, new FrameLayout.LayoutParams(-1, -1));
        overlayIntro.bringToFront();

        introHandler.removeCallbacks(introTimeout);
        introHandler.postDelayed(introTimeout, 18_000L);
    }

    private void arrancarReproductorIntro(SurfaceTexture st) {
        if (!introActiva) return;
        liberarReproductorIntro();
        try (AssetFileDescriptor afd = getResources().openRawResourceFd(introRawId)) {
            if (afd == null) {
                cerrarIntro(false);
                return;
            }
            MediaPlayer mp = new MediaPlayer();
            introPlayer = mp;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build());
            mp.setOnVideoSizeChangedListener((player, w, h) -> {
                if (w > 0 && h > 0) ajustarTamanoVideoIntro(w, h);
            });
            mp.setOnCompletionListener(player -> cerrarIntro(true));
            mp.setOnErrorListener((player, what, extra) -> {
                android.util.Log.w("CrowCountry", "Intro video error " + what + "/" + extra);
                cerrarIntro(false);
                return true;
            });
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            introSurface = new Surface(st);
            mp.setSurface(introSurface);
            mp.prepare();
            int vw = mp.getVideoWidth();
            int vh = mp.getVideoHeight();
            if (vw > 0 && vh > 0) ajustarTamanoVideoIntro(vw, vh);
            mp.setVolume(1.0f, 1.0f);
            mp.start();
            mp.setVolume(1.0f, 1.0f);
        } catch (Throwable t) {
            android.util.Log.w("CrowCountry", "No se pudo reproducir la intro", t);
            cerrarIntro(false);
        }
    }

    private void ajustarTamanoVideoIntro(int vw, int vh) {
        if (vw <= 0 || vh <= 0) return;
        introVideoW = vw;
        introVideoH = vh;
        if (overlayIntro == null || introVideoView == null) return;
        int cw = overlayIntro.getWidth();
        int ch = overlayIntro.getHeight();
        if (cw <= 0 || ch <= 0) return;

        float videoAspect = (float) vw / vh;
        float viewAspect = (float) cw / ch;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) introVideoView.getLayoutParams();
        Matrix matrix = new Matrix();
        if (viewAspect > videoAspect) {
            int th = ch;
            int tw = Math.round(ch * videoAspect);
            if (lp == null || lp.width != tw || lp.height != th || lp.gravity != Gravity.CENTER) {
                introVideoView.setLayoutParams(new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));
            }
            introVideoView.setTransform(matrix);
        } else {
            if (lp == null || lp.width != FrameLayout.LayoutParams.MATCH_PARENT
                    || lp.height != FrameLayout.LayoutParams.MATCH_PARENT
                    || lp.gravity != Gravity.CENTER) {
                introVideoView.setLayoutParams(new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER));
            }
            float scaleX = videoAspect / viewAspect;
            matrix.setScale(scaleX, 1f, cw * 0.5f, ch * 0.5f);
            introVideoView.setTransform(matrix);
        }
    }

    private void liberarReproductorIntro() {
        MediaPlayer mp = introPlayer;
        introPlayer = null;
        if (mp != null) {
            try { mp.setOnCompletionListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnErrorListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnVideoSizeChangedListener(null); } catch (RuntimeException ignored) {}
            try { mp.stop(); } catch (IllegalStateException ignored) {}
            try { mp.release(); } catch (RuntimeException ignored) {}
        }
        Surface s = introSurface;
        introSurface = null;
        if (s != null) {
            try { s.release(); } catch (RuntimeException ignored) {}
        }
    }

    private void cerrarIntro(boolean completado) {
        if (!introActiva) return;
        introActiva = false;
        introHandler.removeCallbacks(introTimeout);
        liberarReproductorIntro();
        if (completado) {
            Ajustes.setIntroVista(this, true);
        }
        final FrameLayout overlay = overlayIntro;
        overlayIntro = null;
        introVideoView = null;
        if (overlay != null) {
            overlay.animate()
                    .alpha(0f)
                    .setDuration(220L)
                    .withEndAction(() -> {
                        if (raiz != null) raiz.removeView(overlay);
                    })
                    .start();
        }
        esperandoPostIntro = true;
        introHandler.removeCallbacks(arrancarBsoPostIntro);
        introHandler.removeCallbacks(verificarBsoLauncher);
        introHandler.postDelayed(arrancarBsoPostIntro, 180L);
        if (fondoVivo != null) fondoVivo.iniciar();
        Estilo.pantallaCompleta(this);
        if (botones[ultimo] != null) botones[ultimo].requestFocus();
    }

    private void actualizarAvisoBso() {
        if (avisoBso == null || isFinishing() || isDestroyed()) return;
        if (introActiva || esperandoPostIntro || !Ajustes.musicaLanzador(this) || MusicaLanzador.estaSonando()) {
            avisoBso.setVisibility(View.GONE);
            return;
        }
        avisoBso.setText("🔇 " + MusicaLanzador.estado(this));
        avisoBso.setVisibility(View.VISIBLE);
        avisoBso.bringToFront();
    }

    private void intentarRecuperarBsoSiFalta() {
        if (bsoAutoRecuperado || !Ajustes.musicaLanzador(this)) return;
        if (MusicaLanzador.hayPista(this)) return;
        if (!"dir".equals(Ajustes.dataSource(this))) return;
        String savedUri = Ajustes.safUri(this);
        if (savedUri == null || savedUri.isEmpty()) return;
        bsoAutoRecuperado = true;
        final Uri treeUri = Uri.parse(savedUri);
        new Thread(() -> {
            try {
                String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
                String[] foundDataDoc = { null };
                String[] foundBsoDoc = { null };
                String[] foundBsoExt = { ".mp3" };
                int[] bestBsoPrio = { 0 };
                buscarEnArbolSaf(treeUri, rootDocId, 0, foundDataDoc, foundBsoDoc, foundBsoExt, bestBsoPrio);
                if (foundBsoDoc[0] != null) {
                    File bsoDir = Ajustes.carpetaBso(this);
                    if (!bsoDir.exists()) bsoDir.mkdirs();
                    File bsoTmp = new File(bsoDir, "bso_tema.tmp");
                    Uri bsoUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, foundBsoDoc[0]);
                    long escrito = copiarUriAArchivo(bsoUri, bsoTmp);
                    if (escrito > 200 * 1024L) {
                        limpiarBsoAnterior(bsoDir, bsoTmp);
                        File dst = new File(bsoDir, "bso_tema" + foundBsoExt[0]);
                        if (bsoTmp.renameTo(dst)) {
                            introHandler.post(() -> {
                                if (actividadVisible && !isFinishing() && !isDestroyed() && !introActiva) {
                                    MusicaLanzador.recargar(LanzadorActivity.this);
                                    introHandler.postDelayed(verificarBsoLauncher, 1000L);
                                }
                            });
                        } else {
                            bsoTmp.delete();
                        }
                    } else {
                        bsoTmp.delete();
                    }
                }
            } catch (Throwable ignored) {}
        }, "bso-autorecover").start();
    }

    // ------------------------------------------------------------------ jugar / importar

    private boolean apkTieneMolde() {
        try (InputStream in = getAssets().open("cc/manifest.tsv")) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private boolean obbListo() {
        File obb = Ajustes.obbArchivo(this);
        if (!obb.isFile() || obb.length() <= 1024L) {
            return false;
        }
        String apkId = Ajustes.leerManifestIdApk(this);
        if (apkId.isEmpty() || apkId.equals(Ajustes.obbId(this))) return true;
        // Respaldo junto a la OBB, por si la preferencia guardada se ha perdido
        if (apkId.equals(leerIdJuntoObb(obb))) {
            Ajustes.setObbId(this, apkId);
            return true;
        }
        return false;
    }

    private static String leerIdJuntoObb(File obb) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.FileReader(obb.getPath() + ".id"))) {
            String s = r.readLine();
            return s == null ? "" : s.trim();
        } catch (IOException e) {
            return "";
        }
    }

    private void jugar() {
        jugar(false);
    }

    private void jugar(boolean inicioRapido) {
        inicioRapidoTrasImportar = inicioRapido;
        if (!Ajustes.datosImportados(this)) {
            mostrarDialogoImportar(true, false);
            return;
        }
        if (apkTieneMolde() && !obbListo()) {
            String savedUri = Ajustes.safUri(this);
            if (savedUri != null && !savedUri.isEmpty()) {
                reconstruirObbAutomaticamente(Uri.parse(savedUri), Ajustes.dataSource(this));
                return;
            }
            mostrarDialogoImportar(true, true);
            return;
        }
        if (inicioRapido && leerUltimoGuardadoEtiqueta() == null) {
            Toast.makeText(this, Idioma.t(this, "No hay partida guardada todavía — abriendo menú principal"), Toast.LENGTH_SHORT).show();
        }
        esperandoPostIntro = false;
        introHandler.removeCallbacks(introTimeout);
        introHandler.removeCallbacks(arrancarBsoPostIntro);
        introHandler.removeCallbacks(verificarBsoLauncher);
        MusicaLanzador.parar();
        Ajustes.recargarDesdeArchivo(this);
        Ajustes.sincronizarArchivo(this);
        lanzarUnity();
    }

    private void reconstruirObbAutomaticamente(final Uri uri, final String source) {
        if ("dir".equals(source)) {
            importarCarpeta(uri, true, true);
        } else {
            importarZip(uri, true, true);
        }
    }

    private void lanzarUnity() {
        try {
            Intent i = new Intent(this, JuegoActivity.class);
            i.putExtra("inicio_rapido", inicioRapidoTrasImportar);
            inicioRapidoTrasImportar = false;
            startActivity(i);
        } catch (Throwable t) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(Idioma.t(this, "No se pudo iniciar el juego"))
                    .setMessage(t.getMessage() != null ? t.getMessage() : t.toString())
                    .setPositiveButton(Idioma.t(this, "Aceptar"), null)
                    .show();
        }
    }

    private void mostrarDialogoImportar(final boolean alTerminarJugar) {
        mostrarDialogoImportar(alTerminarJugar, false);
    }

    private void mostrarDialogoImportar(final boolean alTerminarJugar, final boolean actualizacion) {
        if (importando) return;
        jugarTrasImportar = alTerminarJugar;
        String titulo = Idioma.t(this, actualizacion
                ? "Actualizar datos OBB"
                : "Importar Crow Country (PC)");
        String mensaje = Idioma.t(this, actualizacion
                ? "Esta nueva versión necesita actualizar los datos OBB desde tu archivo Crow Country.zip o carpeta de PC. Tus partidas y logros se conservarán."
                : "Selecciona directamente tu archivo Crow Country.zip (sin descomprimir), o una carpeta ya descomprimida que contenga Crow Country_Data. Se importa una sola vez.");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(titulo)
                .setMessage(mensaje)
                .setPositiveButton(Idioma.t(this, "Elegir .zip"), (d, w) -> abrirSelectorZip())
                .setNeutralButton(Idioma.t(this, "Elegir carpeta"), (d, w) -> abrirSelectorCarpeta())
                .setNegativeButton(Idioma.t(this, "Cancelar"), null)
                .show();
    }

    private void abrirSelectorZip() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
            });
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_ZIP);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el selector: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void abrirSelectorCarpeta() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.putExtra("android.provider.extra.SHOW_ADVANCED", true);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_DIR);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el selector de carpetas: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_ZIP) {
            try {
                int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(
                        uri, flags != 0 ? flags : Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            importarZip(uri, jugarTrasImportar, false);
        } else if (req == REQ_DIR) {
            try {
                int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(
                        uri, flags != 0 ? flags : Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            importarCarpeta(uri, jugarTrasImportar, false);
        }
    }

    private long obtenerTamanoUri(Uri uri) {
        try (Cursor cur = getContentResolver().query(uri, new String[] { OpenableColumns.SIZE }, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) {
                long sz = cur.getLong(0);
                if (sz > 0) return sz;
            }
        } catch (Exception ignored) {}
        try (AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (afd != null && afd.getLength() > 0) return afd.getLength();
        } catch (Exception ignored) {}
        return -1;
    }

    private static int prioridadBso(String pathLower) {
        boolean esMp3Ogg = pathLower.endsWith(".mp3") || pathLower.endsWith(".ogg");
        boolean esWavM4a = pathLower.endsWith(".wav") || pathLower.endsWith(".m4a");
        boolean esFlac = pathLower.endsWith(".flac");
        if (!esMp3Ogg && !esWavM4a && !esFlac) return 0;
        int base;
        if (pathLower.contains("welcome to crow country")) base = 40;
        else if (pathLower.contains("you came back")) base = 30;
        else if (pathLower.contains("original soundtrack") || pathLower.contains("soundtrack")) base = 20;
        else base = 10;
        if (esMp3Ogg) return base + 2;
        if (esWavM4a) return base + 1;
        return base;
    }

    private static String extensionAudio(String pathLower) {
        if (pathLower.endsWith(".ogg")) return ".ogg";
        if (pathLower.endsWith(".wav")) return ".wav";
        if (pathLower.endsWith(".m4a")) return ".m4a";
        if (pathLower.endsWith(".flac")) return ".flac";
        return ".mp3";
    }

    private static final class MoldeOnlyIo implements CrowObbBuilder.Io {
        private final android.content.res.AssetManager assets;
        MoldeOnlyIo(android.content.res.AssetManager assets) { this.assets = assets; }
        @Override public InputStream molde(String name) throws IOException {
            return assets.open("cc/molde/" + name);
        }
        @Override public FileChannel source(String name) throws IOException {
            throw new IOException("Fuente no asignada: " + name);
        }
        @Override public long base(String name) { return 0; }
        @Override public void progress(long done, long total) {}
    }

    private static final class FuentesObbIo implements CrowObbBuilder.Io {
        private final android.content.res.AssetManager assets;
        private final Map<String, File> fuentes;
        private final Map<String, FileChannel> canales;
        private final Map<String, Map<String, File>> bundlesDesempaquetados = new HashMap<>();
        private final File tempUnpackDir;
        private final Handler ui;
        private final ProgressBar barra;
        private long ultimaMarca;

        FuentesObbIo(android.content.res.AssetManager assets, Map<String, File> fuentes,
                     Map<String, FileChannel> canales, File tempUnpackDir, Handler ui, ProgressBar barra) {
            this.assets = assets;
            this.fuentes = fuentes;
            this.canales = canales;
            this.tempUnpackDir = tempUnpackDir;
            this.ui = ui;
            this.barra = barra;
        }

        @Override public InputStream molde(String name) throws IOException {
            return assets.open("cc/molde/" + name);
        }

        @Override public FileChannel source(String name) throws IOException {
            String norm = name.replace('\\', '/');
            String key = norm.toLowerCase(Locale.ROOT);
            FileChannel ch = canales.get(key);
            if (ch == null) {
                File f;
                int bang = norm.indexOf('!');
                if (bang > 0) {
                    String bundleKey = norm.substring(0, bang).toLowerCase(Locale.ROOT);
                    String cabKey = norm.substring(bang + 1).toLowerCase(Locale.ROOT);
                    Map<String, File> cabs = bundlesDesempaquetados.get(bundleKey);
                    if (cabs == null) {
                        File bundleFile = fuentes.get(bundleKey);
                        if (bundleFile == null || !bundleFile.isFile()) {
                            throw new IOException("No se encontró bundle: " + norm.substring(0, bang));
                        }
                        File subDir = new File(tempUnpackDir, Integer.toHexString(bundleKey.hashCode()));
                        cabs = CrowObbBuilder.unpackUnityFs(bundleFile, subDir);
                        bundlesDesempaquetados.put(bundleKey, cabs);
                    }
                    f = cabs.get(cabKey);
                    if (f == null || !f.isFile()) {
                        throw new IOException("No se encontró CAB en bundle: " + name);
                    }
                } else {
                    f = fuentes.get(key);
                    if (f == null || !f.isFile()) throw new IOException("No se encontró fuente: " + name);
                }
                ch = new FileInputStream(f).getChannel();
                canales.put(key, ch);
            }
            return ch;
        }

        @Override public long base(String name) { return 0; }

        @Override public void progress(long done, long total) {
            long ahora = SystemClock.uptimeMillis();
            if (ahora - ultimaMarca < 120 && done < total) return;
            ultimaMarca = ahora;
            final int p = (int) (done * 1000L / Math.max(1L, total));
            ui.post(() -> barra.setProgress(p));
        }
    }

    private CrowObbBuilder cargarObbBuilder() {
        try (InputStream man = getAssets().open("cc/manifest.tsv")) {
            CrowObbBuilder builder = new CrowObbBuilder(new MoldeOnlyIo(getAssets()));
            return builder.parse(man) ? builder : null;
        } catch (IOException e) {
            return null;
        }
    }

    private void construirObbDesdeFuentes(final CrowObbBuilder spec, final Map<String, File> fuentes,
                                          final Handler ui, final TextView texto, final ProgressBar barra) throws IOException {
        for (CrowObbBuilder.Src s : spec.mSrcs) {
            if (!fuentes.containsKey(s.name.replace('\\', '/').toLowerCase(Locale.ROOT))) {
                throw new IOException("Falta el archivo necesario para la OBB: " + s.name);
            }
        }
        final Map<String, FileChannel> canales = new HashMap<>();
        final File tempUnpackDir = new File(new File(getCacheDir(), "obb_src_tmp"), "_unpacked_bundles");
        try {
            CrowObbBuilder builder = new CrowObbBuilder(
                    new FuentesObbIo(getAssets(), fuentes, canales, tempUnpackDir, ui, barra));
            try (InputStream man = getAssets().open("cc/manifest.tsv")) {
                if (!builder.parse(man)) throw new IOException("Manifiesto OBB inválido.");
            }
            ui.post(() -> {
                texto.setText("Generando archivo OBB local…");
                barra.setIndeterminate(false);
                barra.setProgress(0);
            });
            File destino = Ajustes.obbArchivo(this);
            File dirObb = destino.getParentFile();
            if (dirObb != null && !dirObb.exists()) dirObb.mkdirs();
            File tmpObb = new File(dirObb, destino.getName() + ".tmp");
            String obbId = builder.writeZip(tmpObb);
            if (destino.exists()) destino.delete();
            if (!tmpObb.renameTo(destino)) {
                throw new IOException("No se pudo guardar la OBB en " + destino.getAbsolutePath());
            }
            File[] obbs = dirObb != null ? dirObb.listFiles() : null;
            if (obbs != null) {
                String actual = destino.getName();
                for (File f : obbs) {
                    if (f.isFile() && f.getName().startsWith("main.") && f.getName().endsWith(".obb")
                            && !f.getName().equals(actual)) {
                        f.delete();
                    }
                }
            }
            Ajustes.setObbId(this, obbId);
            try (OutputStream o = new FileOutputStream(destino.getPath() + ".id")) {
                o.write(obbId.getBytes(StandardCharsets.UTF_8));
            }
        } finally {
            for (FileChannel ch : canales.values()) {
                try { ch.close(); } catch (IOException ignored) {}
            }
        }
    }

    private AlertDialog crearDialogoProgreso(String titulo, TextView texto, ProgressBar barra) {
        LinearLayout caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setPadding(Estilo.dp(this, 24), Estilo.dp(this, 16), Estilo.dp(this, 24), Estilo.dp(this, 8));
        barra.setMax(1000);
        caja.addView(texto);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Estilo.dp(this, 12);
        caja.addView(barra, lp);
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(titulo)
                .setView(caja)
                .setCancelable(false)
                .show();
    }

    private void importarZip(final Uri uri, final boolean lanzarDespues, final boolean autoReconstruir) {
        if (importando) return;
        importando = true;
        final String titulo = autoReconstruir ? "Actualizando datos para esta versión…" : "Importando Crow Country";
        final TextView texto = Estilo.texto(this, autoReconstruir ? "Reconstruyendo OBB desde tu archivo guardado…" : "Abriendo archivo ZIP…", 15, Estilo.TEXTO, false);
        final ProgressBar barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        final AlertDialog dialogo = crearDialogoProgreso(titulo, texto, barra);
        final Handler ui = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            String error = null;
            boolean bsoCopiada = false;
            int archivosData = 0;
            File tempSrcDir = new File(getCacheDir(), "obb_src_tmp");
            try {
                borrar(tempSrcDir);
                final long totalBytes = obtenerTamanoUri(uri);
                ui.post(() -> {
                    if (totalBytes <= 0) barra.setIndeterminate(true);
                    else barra.setIndeterminate(false);
                });

                CrowObbBuilder obbSpec = apkTieneMolde() ? cargarObbBuilder() : null;
                Map<String, String> necesarios = new HashMap<>();
                Map<String, File> extraidos = new HashMap<>();
                if (obbSpec != null) {
                    for (CrowObbBuilder.Src s : obbSpec.mSrcs) {
                        necesarios.put(s.name.replace('\\', '/').toLowerCase(Locale.ROOT), s.name);
                    }
                }

                boolean encontradoGGM = false;
                int mejorPrioridadBso = 0;
                File bsoDir = Ajustes.carpetaBso(this);
                File bsoTmp = new File(bsoDir, "bso_tema.tmp");
                String mejorExtBso = ".mp3";
                byte[] buf = new byte[64 * 1024];
                long ultimoUi = 0;

                try (InputStream raw = getContentResolver().openInputStream(uri)) {
                    if (raw == null) throw new IOException("No se pudo abrir el archivo seleccionado.");
                    ConteoInputStream conteo = new ConteoInputStream(new BufferedInputStream(raw, 64 * 1024));
                    try (ZipInputStream zip = new ZipInputStream(conteo)) {
                        ZipEntry e;
                        while ((e = zip.getNextEntry()) != null) {
                            if (e.isDirectory()) {
                                zip.closeEntry();
                                continue;
                            }
                            String norm = e.getName().replace('\\', '/');
                            String lower = norm.toLowerCase(Locale.ROOT);

                            int dataIdx = lower.indexOf("crow country_data/");
                            if (dataIdx >= 0) {
                                archivosData++;
                                String rel = norm.substring(dataIdx + "crow country_data/".length());
                                String relLower = rel.toLowerCase(Locale.ROOT);
                                if (relLower.equals("globalgamemanagers")) {
                                    encontradoGGM = true;
                                }
                                if (obbSpec != null && necesarios.containsKey(relLower)) {
                                    File out = new File(tempSrcDir, rel);
                                    String baseDir = tempSrcDir.getCanonicalPath() + File.separator;
                                    if (!out.getCanonicalPath().startsWith(baseDir)) {
                                        throw new IOException("Ruta inválida en ZIP: " + rel);
                                    }
                                    File parent = out.getParentFile();
                                    if (parent != null) parent.mkdirs();
                                    ui.post(() -> texto.setText("Extrayendo " + rel + "…"));
                                    try (OutputStream o = new FileOutputStream(out)) {
                                        int n;
                                        while ((n = zip.read(buf)) > 0) o.write(buf, 0, n);
                                    }
                                    extraidos.put(relLower, out);
                                }
                            } else {
                                int prio = prioridadBso(lower);
                                if (prio > mejorPrioridadBso) {
                                    if (!bsoDir.exists()) bsoDir.mkdirs();
                                    long escrito = 0;
                                    try (OutputStream o = new FileOutputStream(bsoTmp)) {
                                        int n;
                                        while ((n = zip.read(buf)) > 0) {
                                            o.write(buf, 0, n);
                                            escrito += n;
                                        }
                                    }
                                    if (escrito > 200 * 1024) {
                                        mejorPrioridadBso = prio;
                                        mejorExtBso = extensionAudio(lower);
                                        bsoCopiada = true;
                                    } else {
                                        bsoTmp.delete();
                                    }
                                }
                            }
                            zip.closeEntry();

                            if (totalBytes > 0) {
                                long ahora = SystemClock.uptimeMillis();
                                if (ahora - ultimoUi >= 120) {
                                    ultimoUi = ahora;
                                    final int p = (int) Math.min(1000L, conteo.leidos * 1000L / totalBytes);
                                    final String msg = encontradoGGM
                                            ? "Leyendo ZIP… (" + archivosData + " archivos verificados)"
                                            : "Buscando Crow Country_Data dentro del ZIP…";
                                    ui.post(() -> {
                                        barra.setProgress(p);
                                        texto.setText(msg);
                                    });
                                }
                            }
                        }
                    }
                }

                if (!encontradoGGM) {
                    throw new IOException("El archivo ZIP no contiene Crow Country_Data/globalgamemanagers.");
                }

                if (bsoCopiada && bsoTmp.isFile()) {
                    MusicaLanzador.parar();
                    limpiarBsoAnterior(bsoDir, bsoTmp);
                    File destinoBso = new File(bsoDir, "bso_tema" + mejorExtBso);
                    if (!bsoTmp.renameTo(destinoBso)) {
                        bsoTmp.delete();
                        bsoCopiada = false;
                    }
                }

                if (obbSpec != null) {
                    construirObbDesdeFuentes(obbSpec, extraidos, ui, texto, barra);
                }

                escribirMarca("zip", archivosData, bsoCopiada);
                Ajustes.setSafUri(this, uri.toString());
                Ajustes.setDataSource(this, "zip");
                Ajustes.setDataReady(this, true);
            } catch (Throwable t) {
                error = t.getMessage() != null ? t.getMessage() : t.toString();
            } finally {
                borrar(tempSrcDir);
                importando = false;
            }

            final String fallo = error;
            final boolean conBso = bsoCopiada;
            ui.post(() -> {
                try { dialogo.dismiss(); } catch (Exception ignored) {}
                if (fallo == null) {
                    MusicaLanzador.recargar(this);
                    Toast.makeText(this,
                            autoReconstruir
                                    ? "Datos actualizados"
                                    : ("Crow Country importado en OBB" + (conBso ? " (con BSO)" : "") + "."),
                            Toast.LENGTH_LONG).show();
                    if (lanzarDespues) {
                        MusicaLanzador.parar();
                        lanzarUnity();
                    } else if (botones[0] != null) {
                        botones[0].requestFocus();
                    }
                } else if (autoReconstruir) {
                    Toast.makeText(this,
                            "No se pudo reutilizar el archivo guardado; vuelve a seleccionarlo.",
                            Toast.LENGTH_LONG).show();
                    mostrarDialogoImportar(lanzarDespues, true);
                } else {
                    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("No se pudo importar")
                            .setMessage(fallo)
                            .setPositiveButton("Aceptar", null)
                            .show();
                }
            });
        }, "importar-zip").start();
    }

    private void importarCarpeta(final Uri treeUri, final boolean lanzarDespues, final boolean autoReconstruir) {
        if (importando) return;
        importando = true;
        final String titulo = autoReconstruir ? "Actualizando datos para esta versión…" : "Importando Crow Country";
        final TextView texto = Estilo.texto(this, autoReconstruir ? "Reconstruyendo OBB desde tu carpeta guardada…" : "Analizando carpeta seleccionada…", 15, Estilo.TEXTO, false);
        final ProgressBar barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barra.setIndeterminate(true);
        final AlertDialog dialogo = crearDialogoProgreso(titulo, texto, barra);
        final Handler ui = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            String error = null;
            boolean bsoCopiada = false;
            int archivosData = 0;
            File tempSrcDir = new File(getCacheDir(), "obb_src_tmp");
            try {
                borrar(tempSrcDir);
                String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
                String[] foundDataDoc = { null };
                String[] foundBsoDoc = { null };
                String[] foundBsoExt = { ".mp3" };
                int[] bestBsoPrio = { 0 };
                buscarEnArbolSaf(treeUri, rootDocId, 0, foundDataDoc, foundBsoDoc, foundBsoExt, bestBsoPrio);

                if (foundDataDoc[0] == null) {
                    throw new IOException("No se encontró Crow Country_Data/globalgamemanagers en esa carpeta.");
                }

                CrowObbBuilder obbSpec = apkTieneMolde() ? cargarObbBuilder() : null;
                Map<String, String> docPorRel = new HashMap<>();
                indexarCarpetaSaf(treeUri, foundDataDoc[0], "", docPorRel);
                archivosData = docPorRel.size();

                if (foundBsoDoc[0] != null) {
                    ui.post(() -> texto.setText("Copiando banda sonora del lanzador…"));
                    File bsoDir = Ajustes.carpetaBso(this);
                    if (!bsoDir.exists()) bsoDir.mkdirs();
                    File bsoTmp = new File(bsoDir, "bso_tema.tmp");
                    Uri bsoUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, foundBsoDoc[0]);
                    long escrito = copiarUriAArchivo(bsoUri, bsoTmp);
                    if (escrito > 200 * 1024) {
                        MusicaLanzador.parar();
                        limpiarBsoAnterior(bsoDir, bsoTmp);
                        File dst = new File(bsoDir, "bso_tema" + foundBsoExt[0]);
                        if (bsoTmp.renameTo(dst)) bsoCopiada = true;
                        else bsoTmp.delete();
                    } else {
                        bsoTmp.delete();
                    }
                }

                if (obbSpec != null) {
                    Map<String, File> extraidos = new HashMap<>();
                    for (CrowObbBuilder.Src s : obbSpec.mSrcs) {
                        String key = s.name.replace('\\', '/').toLowerCase(Locale.ROOT);
                        String docId = docPorRel.get(key);
                        if (docId == null) throw new IOException("Falta en carpeta: " + s.name);
                        ui.post(() -> texto.setText("Copiando " + s.name + "…"));
                        File out = new File(tempSrcDir, s.name);
                        File parent = out.getParentFile();
                        if (parent != null) parent.mkdirs();
                        copiarUriAArchivo(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId), out);
                        extraidos.put(key, out);
                    }
                    construirObbDesdeFuentes(obbSpec, extraidos, ui, texto, barra);
                }

                escribirMarca("dir", archivosData, bsoCopiada);
                Ajustes.setSafUri(this, treeUri.toString());
                Ajustes.setDataSource(this, "dir");
                Ajustes.setDataReady(this, true);
            } catch (Throwable t) {
                error = t.getMessage() != null ? t.getMessage() : t.toString();
            } finally {
                borrar(tempSrcDir);
                importando = false;
            }

            final String fallo = error;
            final boolean conBso = bsoCopiada;
            ui.post(() -> {
                try { dialogo.dismiss(); } catch (Exception ignored) {}
                if (fallo == null) {
                    MusicaLanzador.recargar(this);
                    Toast.makeText(this,
                            autoReconstruir
                                    ? "Datos actualizados"
                                    : ("Crow Country importado" + (conBso ? " (con BSO)" : "")),
                            Toast.LENGTH_LONG).show();
                    if (lanzarDespues) {
                        MusicaLanzador.parar();
                        lanzarUnity();
                    } else if (botones[0] != null) {
                        botones[0].requestFocus();
                    }
                } else if (autoReconstruir) {
                    Toast.makeText(this,
                            "No se pudo reutilizar la carpeta guardada; vuelve a seleccionarla.",
                            Toast.LENGTH_LONG).show();
                    mostrarDialogoImportar(lanzarDespues, true);
                } else {
                    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("No se pudo importar")
                            .setMessage(fallo)
                            .setPositiveButton("Aceptar", null)
                            .show();
                }
            });
        }, "importar-carpeta").start();
    }

    private void buscarEnArbolSaf(Uri treeUri, String dirDocId, int depth,
                                  String[] foundDataDoc, String[] foundBsoDoc,
                                  String[] foundBsoExt, int[] bestBsoPrio) {
        if (depth > 5) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId);
        String[] cols = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (Cursor c = getContentResolver().query(children, cols, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (id == null || name == null) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                boolean isDir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                if (isDir) {
                    if (lower.equals("crow country_data") && foundDataDoc[0] == null) {
                        if (contieneGlobalGameManagers(treeUri, id)) {
                            foundDataDoc[0] = id;
                        }
                    } else {
                        buscarEnArbolSaf(treeUri, id, depth + 1, foundDataDoc, foundBsoDoc, foundBsoExt, bestBsoPrio);
                    }
                } else if (lower.equals("globalgamemanagers") && foundDataDoc[0] == null) {
                    foundDataDoc[0] = dirDocId;
                } else {
                    int prio = prioridadBso(lower);
                    if (prio > bestBsoPrio[0]) {
                        bestBsoPrio[0] = prio;
                        foundBsoDoc[0] = id;
                        foundBsoExt[0] = extensionAudio(lower);
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private boolean contieneGlobalGameManagers(Uri treeUri, String dirDocId) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId);
        String[] cols = { DocumentsContract.Document.COLUMN_DISPLAY_NAME };
        try (Cursor c = getContentResolver().query(children, cols, null, null, null)) {
            if (c == null) return false;
            while (c.moveToNext()) {
                String name = c.getString(0);
                if (name != null && name.equalsIgnoreCase("globalgamemanagers")) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void indexarCarpetaSaf(Uri treeUri, String dirDocId, String prefijo, Map<String, String> out) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId);
        String[] cols = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (Cursor c = getContentResolver().query(children, cols, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (id == null || name == null) continue;
                String rel = prefijo.isEmpty() ? name : prefijo + "/" + name;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    indexarCarpetaSaf(treeUri, id, rel, out);
                } else {
                    out.put(rel.toLowerCase(Locale.ROOT), id);
                }
            }
        } catch (Exception ignored) {}
    }

    private long copiarUriAArchivo(Uri uri, File dst) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new IOException("No se pudo leer " + uri);
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
        }
        return total;
    }

    private static void limpiarBsoAnterior(File bsoDir, File conservar) {
        File[] list = bsoDir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (!f.equals(conservar) && f.isFile()) f.delete();
        }
    }

    private void escribirMarca(String source, int archivos, boolean bso) throws IOException {
        File dir = Ajustes.carpetaDatos(this);
        if (!dir.exists()) dir.mkdirs();
        File marca = new File(dir, "importado.txt");
        String txt = "source=" + source + "\nfiles=" + archivos + "\nbso=" + bso + "\n";
        try (OutputStream o = new FileOutputStream(marca)) {
            o.write(txt.getBytes(StandardCharsets.UTF_8));
        }
    }

    static void borrar(File f) {
        if (f == null || !f.exists()) return;
        File[] hijos = f.listFiles();
        if (hijos != null) for (File h : hijos) borrar(h);
        f.delete();
    }

    @Override
    protected void onStart() {
        super.onStart();
        actividadVisible = true;
        if (introActiva) {
            introHandler.removeCallbacks(introTimeout);
            introHandler.postDelayed(introTimeout, 18_000L);
            if (introPlayer != null) {
                try {
                    if (!introPlayer.isPlaying()) introPlayer.start();
                } catch (IllegalStateException ignored) {}
            }
        } else {
            MusicaLanzador.entrar(this);
            if (fondoVivo != null) fondoVivo.iniciar();
        }
    }

    @Override
    protected void onPause() {
        if (introActiva && introPlayer != null) {
            try {
                if (introPlayer.isPlaying()) introPlayer.pause();
            } catch (IllegalStateException ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        actividadVisible = false;
        esperandoPostIntro = false;
        introHandler.removeCallbacks(introTimeout);
        introHandler.removeCallbacks(arrancarBsoPostIntro);
        introHandler.removeCallbacks(verificarBsoLauncher);
        if (introActiva) {
            if (introPlayer != null) {
                try {
                    if (introPlayer.isPlaying()) introPlayer.pause();
                } catch (IllegalStateException ignored) {}
            }
        } else {
            if (fondoVivo != null) fondoVivo.detener();
            MusicaLanzador.salir(this);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        introHandler.removeCallbacks(introTimeout);
        introHandler.removeCallbacks(arrancarBsoPostIntro);
        introHandler.removeCallbacks(verificarBsoLauncher);
        liberarReproductorIntro();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("salir_app", false)) {
            finishAndRemoveTask();
            return;
        }
        if (intent != null && intent.getBooleanExtra("importar_datos", false)) {
            intent.removeExtra("importar_datos");
            if (raiz != null) {
                raiz.post(() -> mostrarDialogoImportar(false));
            } else {
                mostrarDialogoImportar(false);
            }
        }
    }

    private void refrescarTextosIdioma() {
        if (txtSalirTitulo != null) txtSalirTitulo.setText(Idioma.t(this, "¿Quieres salir?"));
        if (txtSalirMsg != null) txtSalirMsg.setText(Idioma.t(this, "Se cerrará el lanzador de Crow Country."));
        if (txtSalirAyuda != null) txtSalirAyuda.setText(Idioma.t(this, "◀ ▶ elegir  ·  Ⓐ confirmar  ·  Ⓑ cancelar"));
        if (btnSalirNo != null) btnSalirNo.setText(Idioma.t(this, "No"));
        if (btnSalirSi != null) btnSalirSi.setText(Idioma.t(this, "Sí"));
        for (int i = 0; i < botones.length && i < NOMBRES.length; i++) {
            if (botones[i] != null) botones[i].setContentDescription(Idioma.t(this, NOMBRES[i]));
        }
        actualizarEtiquetaEstado(ultimo);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ajustes.recargarDesdeArchivo(this);
        if (introActiva) {
            Estilo.pantallaCompleta(this);
            if (introPlayer != null) {
                try {
                    if (!introPlayer.isPlaying()) introPlayer.start();
                } catch (IllegalStateException ignored) {}
            }
            return;
        }
        if (!esperandoPostIntro) {
            MusicaLanzador.asegurar(this);
            introHandler.removeCallbacks(verificarBsoLauncher);
            introHandler.postDelayed(verificarBsoLauncher, 1000L);
        }
        if (fondo != null) {
            int bgId = Estilo.fondoPantalla(this);
            if (bgId != 0) fondo.setImageResource(bgId);
        }
        refrescarTextosIdioma();
        Estilo.pantallaCompleta(this);
        if (botones[ultimo] != null) botones[ultimo].requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (introActiva) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                    || k == KeyEvent.KEYCODE_VOLUME_MUTE) {
                return super.dispatchKeyEvent(e);
            }
            if (introSaltable && e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()
                    && (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK
                    || k == KeyEvent.KEYCODE_ESCAPE)) {
                cerrarIntro(false);
            }
            return true;
        }

        int k = e.getKeyCode();
        boolean salirAbierto = (overlaySalir != null && overlaySalir.getVisibility() == View.VISIBLE);

        if (salirAbierto) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (k == KeyEvent.KEYCODE_DPAD_LEFT && btnSalirNo != null) {
                    btnSalirNo.requestFocus();
                    return true;
                }
                if (k == KeyEvent.KEYCODE_DPAD_RIGHT && btnSalirSi != null) {
                    btnSalirSi.requestFocus();
                    return true;
                }
            }
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                    cerrarDialogoSalir();
                    return true;
                }
                if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER
                        || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    View v = getCurrentFocus();
                    if (v == btnSalirSi || v == btnSalirNo) v.performClick();
                    return true;
                }
            }
            if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_BUTTON_B
                    || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT
                    || k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
            switch (k) {
                case KeyEvent.KEYCODE_BUTTON_A: {
                    View v = getCurrentFocus();
                    if (v != null) v.performClick();
                    return true;
                }
                case KeyEvent.KEYCODE_BUTTON_START:
                    jugar();
                    return true;
                case KeyEvent.KEYCODE_BUTTON_B:
                case KeyEvent.KEYCODE_BACK:
                    mostrarDialogoSalir();
                    return true;
                default:
                    break;
            }
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A
                || k == KeyEvent.KEYCODE_BUTTON_START
                || k == KeyEvent.KEYCODE_BUTTON_B
                || k == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean tiene) {
        super.onWindowFocusChanged(tiene);
        if (tiene) {
            Estilo.pantallaCompleta(this);
            if (!introActiva && !esperandoPostIntro) {
                MusicaLanzador.asegurar(this);
            }
        }
    }
}
