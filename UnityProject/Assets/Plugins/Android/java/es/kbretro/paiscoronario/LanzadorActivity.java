package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Pantalla principal del lanzador de Crow Country (diseño 1:1 Ferrari-Chic / OutRun,
 *  adaptado a 16:9 y 4:3, mando y táctil, importación directa de .zip sin descomprimir). */
public final class LanzadorActivity extends Activity {
    private static final int REQ_ZIP = 1001;
    private static final int REQ_DIR = 1002;
    private static final String[] ICONOS = {
        "icono_jugar", "icono_opciones", "icono_graficos",
        "icono_backup", "icono_salir"
    };
    private static final String[] NOMBRES = {
        "Jugar", "Opciones", "Calidad gráfica",
        "Backup de partidas", "Salir"
    };

    private TextView estado;
    private final ImageButton[] botones = new ImageButton[ICONOS.length];
    private ImageView fondo;
    private FondoAnimadoView fondoAnimado;
    private boolean esCuadrado;
    private boolean jugarTrasImportar;
    private volatile boolean importando;
    private static int ultimo;

    private static final class FondoAnimadoView extends View {
        private final boolean cuadrado;
        private final android.graphics.Paint pGlow = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint pNoria = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint pCuervo = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path pathCuervo = new android.graphics.Path();
        private final long inicioMs = SystemClock.uptimeMillis();

        FondoAnimadoView(android.content.Context ctx, boolean cuadrado) {
            super(ctx);
            this.cuadrado = cuadrado;
            pNoria.setStyle(android.graphics.Paint.Style.STROKE);
            pCuervo.setStyle(android.graphics.Paint.Style.STROKE);
            pCuervo.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float t = (SystemClock.uptimeMillis() - inicioMs) / 1000f;

            // 1. Noria girando al fondo
            float nx = w * (cuadrado ? 0.21f : 0.17f);
            float ny = h * (cuadrado ? 0.27f : 0.26f);
            float nr = Math.min(w, h) * (cuadrado ? 0.145f : 0.16f);
            float ang = t * 0.22f;

            pNoria.setColor(Color.argb(65, 255, 195, 110));
            pNoria.setStrokeWidth(Math.max(2f, nr * 0.035f));
            c.drawCircle(nx, ny, nr, pNoria);
            pNoria.setStrokeWidth(Math.max(1.2f, nr * 0.02f));
            c.drawCircle(nx, ny, nr * 0.72f, pNoria);

            int radios = 10;
            for (int i = 0; i < radios; i++) {
                float a = ang + (float) (i * (Math.PI * 2.0 / radios));
                float cx = nx + (float) Math.cos(a) * nr;
                float cy = ny + (float) Math.sin(a) * nr;
                pNoria.setColor(Color.argb(48, 240, 175, 95));
                c.drawLine(nx, ny, cx, cy, pNoria);

                pNoria.setColor(Color.argb(95, 255, 180, 75));
                c.drawCircle(cx, cy, Math.max(2.5f, nr * 0.045f), pNoria);
            }

            // 2. Lámparas de fuego parpadeando (izquierda y derecha)
            dibujarLampara(c, w * (cuadrado ? 0.15f : 0.12f), h * (cuadrado ? 0.56f : 0.54f), Math.min(w, h) * 0.085f, t, 0.0f);
            dibujarLampara(c, w * (cuadrado ? 0.84f : 0.87f), h * (cuadrado ? 0.56f : 0.54f), Math.min(w, h) * 0.085f, t, 2.1f);
            dibujarLampara(c, w * (cuadrado ? 0.42f : 0.39f), h * (cuadrado ? 0.46f : 0.45f), Math.min(w, h) * 0.055f, t, 4.3f);

            // 3. Cuervos en el cielo agitando las alas
            dibujarCuervo(c, w, h, t, 0.08f, 0.16f, 0.022f, 0.0f);
            dibujarCuervo(c, w, h, t, 0.14f, 0.22f, 0.017f, 1.7f);
            dibujarCuervo(c, w, h, t, 0.05f, 0.30f, 0.014f, 3.1f);
            dibujarCuervo(c, w, h, t, 0.11f, 0.12f, 0.019f, 4.8f);

            postInvalidateOnAnimation();
        }

        private void dibujarLampara(android.graphics.Canvas c, float x, float y, float baseR, float t, float fase) {
            float parpadeo = 0.78f
                    + 0.14f * (float) Math.sin(t * 7.3f + fase)
                    + 0.08f * (float) Math.sin(t * 17.1f + fase * 1.9f);
            float r = baseR * (0.92f + 0.12f * parpadeo);
            int alpha = Math.max(30, Math.min(135, Math.round(95 * parpadeo)));
            android.graphics.RadialGradient grad = new android.graphics.RadialGradient(
                    x, y, r,
                    new int[] { Color.argb(alpha, 255, 200, 90), Color.argb(alpha / 2, 240, 110, 30), Color.TRANSPARENT },
                    new float[] { 0f, 0.45f, 1f },
                    android.graphics.Shader.TileMode.CLAMP);
            pGlow.setShader(grad);
            c.drawCircle(x, y, r, pGlow);
        }

        private void dibujarCuervo(android.graphics.Canvas c, int w, int h, float t, float velX, float baseY, float esc, float fase) {
            float progreso = ((t * velX + fase * 0.17f) % 1.24f) - 0.12f;
            float cx = w * progreso;
            float cy = h * baseY + (float) Math.sin(t * 1.3f + fase) * (h * 0.018f);
            float wing = Math.min(w, h) * esc;
            float flap = (float) Math.sin(t * 7.5f + fase * 2.3f) * wing * 0.65f;

            pCuervo.setColor(Color.argb(185, 16, 18, 26));
            pCuervo.setStrokeWidth(Math.max(2f, wing * 0.18f));
            pathCuervo.reset();
            pathCuervo.moveTo(cx - wing, cy - flap);
            pathCuervo.quadTo(cx - wing * 0.45f, cy - wing * 0.35f - flap * 0.3f, cx, cy);
            pathCuervo.quadTo(cx + wing * 0.45f, cy - wing * 0.35f - flap * 0.3f, cx + wing, cy - flap);
            c.drawPath(pathCuervo, pCuervo);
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
        if (getIntent().getBooleanExtra("salir_app", false)) {
            finishAndRemoveTask();
            return;
        }
        Ajustes.sincronizarArchivo(this);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);
        raiz.setClipChildren(false);
        raiz.setClipToPadding(false);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int ancho = Math.max(dm.widthPixels, dm.heightPixels);
        int alto = Math.min(dm.widthPixels, dm.heightPixels);
        float proporcion = (float) ancho / Math.max(1, alto);
        esCuadrado = proporcion < 1.5f;

        fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = recurso(esCuadrado ? "fondo_cuadrado" : "fondo_panoramico");
        if (bgId != 0) fondo.setImageResource(bgId);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        fondoAnimado = new FondoAnimadoView(this, esCuadrado);
        raiz.addView(fondoAnimado, new FrameLayout.LayoutParams(-1, -1));

        // Degradado inferior idéntico a Ferrari-Chic para resaltar iconos y etiqueta.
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
        fila.setPadding(0, Estilo.dp(this, 12), 0, Estilo.dp(this, 10));

        int lado = Math.min(Estilo.dp(this, 76), Math.round(alto * 0.175f));
        lado = Math.min(lado, Math.round(ancho * 0.94f / ICONOS.length) - Estilo.dp(this, 16));
        lado = Math.max(lado, Estilo.dp(this, 44));

        for (int i = 0; i < ICONOS.length; i++) {
            final int n = i;
            ImageButton boton = new ImageButton(this);
            int iconId = recurso(ICONOS[i]);
            if (iconId != 0) boton.setImageResource(iconId);
            boton.setScaleType(ImageView.ScaleType.FIT_CENTER);
            boton.setBackground(null);
            boton.setPadding(0, 0, 0, 0);
            boton.setContentDescription(NOMBRES[i]);
            boton.setFocusable(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                boton.setDefaultFocusHighlightEnabled(false);
            }
            boton.setAlpha(0.85f);
            boton.setOnFocusChangeListener((v, tiene) -> {
                v.animate().scaleX(tiene ? 1.18f : 1f).scaleY(tiene ? 1.18f : 1f).setDuration(120).start();
                v.setAlpha(tiene ? 1f : 0.85f);
                if (tiene) {
                    ultimo = n;
                    if (estado != null) estado.setText(NOMBRES[n]);
                }
            });
            boton.setOnClickListener(v -> pulsar(n));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(lado, lado);
            lp.setMargins(Estilo.dp(this, 8), 0, Estilo.dp(this, 8), 0);
            fila.addView(boton, lp);
            botones[i] = boton;
        }

        LinearLayout abajo = new LinearLayout(this);
        abajo.setOrientation(LinearLayout.VERTICAL);
        abajo.setGravity(Gravity.CENTER_HORIZONTAL);
        abajo.setClipChildren(false);
        abajo.setClipToPadding(false);

        if (ultimo >= NOMBRES.length) ultimo = 0;
        estado = Estilo.texto(this, NOMBRES[ultimo], 18, Estilo.TEXTO, true);
        estado.setShadowLayer(8, 0, 0, Estilo.CARMESI);
        estado.setGravity(Gravity.CENTER);

        abajo.addView(fila);
        abajo.addView(estado, new LinearLayout.LayoutParams(-2, -2));

        FrameLayout.LayoutParams lpAbajo = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lpAbajo.bottomMargin = Estilo.dp(this, 14);
        raiz.addView(abajo, lpAbajo);

        setContentView(raiz);
        Estilo.pantallaCompleta(this);
        botones[ultimo].requestFocus();

        if (getIntent().getBooleanExtra("importar_datos", false)) {
            raiz.post(() -> mostrarDialogoImportar(false));
        }
    }

    private int recurso(String nombre) {
        return getResources().getIdentifier(nombre, "drawable", getPackageName());
    }

    private void pulsar(int n) {
        ultimo = n;
        switch (n) {
            case 0:
                jugar();
                break;
            case 1:
                startActivity(new Intent(this, OpcionesActivity.class));
                break;
            case 2:
                startActivity(new Intent(this, OpcionesActivity.class).putExtra(OpcionesActivity.SECCION, 1));
                break;
            case 3:
                startActivity(new Intent(this, BackupActivity.class));
                break;
            default:
                MusicaLanzador.parar();
                finishAndRemoveTask();
                break;
        }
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
        return obb.isFile() && obb.length() > 1024;
    }

    private void jugar() {
        if (!Ajustes.datosImportados(this)) {
            mostrarDialogoImportar(true);
            return;
        }
        if (apkTieneMolde() && !obbListo()) {
            String savedUri = Ajustes.safUri(this);
            if (savedUri != null && !savedUri.isEmpty()) {
                reconstruirObbAutomaticamente(Uri.parse(savedUri), Ajustes.dataSource(this));
                return;
            }
            mostrarDialogoImportar(true);
            return;
        }
        MusicaLanzador.parar();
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
            startActivity(i);
        } catch (Throwable t) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("No se pudo iniciar el juego")
                    .setMessage(t.getMessage() != null ? t.getMessage() : t.toString())
                    .setPositiveButton("Aceptar", null)
                    .show();
        }
    }

    private void mostrarDialogoImportar(final boolean alTerminarJugar) {
        if (importando) return;
        jugarTrasImportar = alTerminarJugar;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Importar Crow Country (PC)")
                .setMessage("Selecciona directamente tu archivo Crow Country.zip (sin descomprimir), "
                        + "o una carpeta ya descomprimida que contenga Crow Country_Data. "
                        + "Se importa una sola vez.")
                .setPositiveButton("Elegir .zip", (d, w) -> abrirSelectorZip())
                .setNeutralButton("Elegir carpeta", (d, w) -> abrirSelectorCarpeta())
                .setNegativeButton("Cancelar", null)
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
        boolean esAudio = pathLower.endsWith(".mp3") || pathLower.endsWith(".ogg") || pathLower.endsWith(".wav");
        if (!esAudio) return 0;
        if (pathLower.contains("welcome to crow country")) return 4;
        if (pathLower.contains("you came back")) return 3;
        if (pathLower.contains("original soundtrack") || pathLower.contains("soundtrack")) return 2;
        return 1;
    }

    private static String extensionAudio(String pathLower) {
        if (pathLower.endsWith(".ogg")) return ".ogg";
        if (pathLower.endsWith(".wav")) return ".wav";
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
        private final Handler ui;
        private final ProgressBar barra;
        private long ultimaMarca;

        FuentesObbIo(android.content.res.AssetManager assets, Map<String, File> fuentes,
                     Map<String, FileChannel> canales, Handler ui, ProgressBar barra) {
            this.assets = assets;
            this.fuentes = fuentes;
            this.canales = canales;
            this.ui = ui;
            this.barra = barra;
        }

        @Override public InputStream molde(String name) throws IOException {
            return assets.open("cc/molde/" + name);
        }

        @Override public FileChannel source(String name) throws IOException {
            String key = name.toLowerCase(Locale.ROOT);
            FileChannel ch = canales.get(key);
            if (ch == null) {
                File f = fuentes.get(key);
                if (f == null || !f.isFile()) throw new IOException("No se encontró fuente: " + name);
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
            if (!fuentes.containsKey(s.name.toLowerCase(Locale.ROOT))) {
                throw new IOException("Falta el archivo necesario para la OBB: " + s.name);
            }
        }
        final Map<String, FileChannel> canales = new HashMap<>();
        try {
            CrowObbBuilder builder = new CrowObbBuilder(
                    new FuentesObbIo(getAssets(), fuentes, canales, ui, barra));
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
                    MusicaLanzador.actualizar(this);
                    Toast.makeText(this,
                            autoReconstruir
                                    ? "Datos actualizados"
                                    : ("Crow Country importado en OBB" + (conBso ? " (con BSO)" : "") + ". Ya puedes borrar el .zip."),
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
                    mostrarDialogoImportar(lanzarDespues);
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
                    MusicaLanzador.actualizar(this);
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
                    mostrarDialogoImportar(lanzarDespues);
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
        if (depth > 3) return;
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
        MusicaLanzador.entrar(this);
    }

    @Override
    protected void onStop() {
        MusicaLanzador.salir();
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (fondo != null) {
            int bgId = recurso(esCuadrado ? "fondo_cuadrado" : "fondo_panoramico");
            if (bgId != 0) fondo.setImageResource(bgId);
        }
        Estilo.pantallaCompleta(this);
        if (botones[ultimo] != null) botones[ultimo].requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_UP) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_BUTTON_A: {
                    View v = getCurrentFocus();
                    if (v != null) v.performClick();
                    return true;
                }
                case KeyEvent.KEYCODE_BUTTON_START:
                    jugar();
                    return true;
                case KeyEvent.KEYCODE_BUTTON_B:
                    return true;
                default:
                    break;
            }
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A
                || e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_START
                || e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean tiene) {
        super.onWindowFocusChanged(tiene);
        if (tiene) Estilo.pantallaCompleta(this);
    }
}
