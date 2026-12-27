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
    private final View[] halos = new View[ICONOS.length];
    private FrameLayout raiz, overlaySalir;
    private android.widget.Button btnSalirNo, btnSalirSi;
    private ImageView fondo;
    private boolean esCuadrado;
    private boolean jugarTrasImportar;
    private volatile boolean importando;
    private static int ultimo;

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

        raiz = new FrameLayout(this);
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
        fila.setPadding(0, Estilo.dp(this, 14), 0, Estilo.dp(this, 10));

        int lado = Math.min(Estilo.dp(this, 74), Math.round(alto * 0.17f));
        lado = Math.min(lado, Math.round(ancho * 0.90f / ICONOS.length) - Estilo.dp(this, 18));
        lado = Math.max(lado, Estilo.dp(this, 44));
        int haloLado = Math.round(lado * 1.48f);

        for (int i = 0; i < ICONOS.length; i++) {
            final int n = i;
            FrameLayout slot = new FrameLayout(this);
            slot.setClipChildren(false);
            slot.setClipToPadding(false);

            final View halo = new View(this);
            halo.setBackground(new Estilo.HaloIconoDrawable(this));
            halo.setAlpha(0f);
            halo.setScaleX(0.85f);
            halo.setScaleY(0.85f);
            halo.setFocusable(false);
            halo.setClickable(false);
            slot.addView(halo, new FrameLayout.LayoutParams(haloLado, haloLado, Gravity.CENTER));
            halos[i] = halo;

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
            boton.setAlpha(0.76f);
            boton.setOnFocusChangeListener((v, tiene) -> {
                v.animate().scaleX(tiene ? 1.09f : 1f).scaleY(tiene ? 1.09f : 1f).setDuration(130).start();
                v.setAlpha(tiene ? 1f : 0.76f);
                halo.animate()
                        .alpha(tiene ? 1f : 0f)
                        .scaleX(tiene ? 1f : 0.82f)
                        .scaleY(tiene ? 1f : 0.82f)
                        .setDuration(150)
                        .start();
                if (tiene) {
                    ultimo = n;
                    if (estado != null) estado.setText(NOMBRES[n]);
                }
            });
            boton.setOnClickListener(v -> pulsar(n));
            slot.addView(boton, new FrameLayout.LayoutParams(lado, lado, Gravity.CENTER));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(lado + Estilo.dp(this, 10), lado + Estilo.dp(this, 10));
            lp.setMargins(Estilo.dp(this, 5), 0, Estilo.dp(this, 5), 0);
            fila.addView(slot, lp);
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

        construirDialogoSalir();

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

        TextView titulo = Estilo.texto(this, "¿Quieres salir?", 19, Estilo.AMBAR, true);
        titulo.setShadowLayer(6, 0, 0, Estilo.CARMESI);
        titulo.setGravity(Gravity.CENTER);
        panel.addView(titulo);

        TextView msg = Estilo.texto(this, "Se cerrará el lanzador de Crow Country.", 13, Estilo.TENUE, false);
        msg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpm = new LinearLayout.LayoutParams(-2, -2);
        lpm.topMargin = Estilo.dp(this, 6);
        lpm.bottomMargin = Estilo.dp(this, 18);
        panel.addView(msg, lpm);

        LinearLayout filaBotones = new LinearLayout(this);
        filaBotones.setOrientation(LinearLayout.HORIZONTAL);
        filaBotones.setGravity(Gravity.CENTER);
        filaBotones.setClipChildren(false);
        filaBotones.setClipToPadding(false);

        btnSalirNo = Estilo.boton(this, "No", false);
        btnSalirNo.setMinWidth(Estilo.dp(this, 108));
        btnSalirNo.setOnClickListener(v -> cerrarDialogoSalir());

        btnSalirSi = Estilo.boton(this, "Sí", true);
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

        TextView ayuda = Estilo.texto(this, "◀ ▶ elegir  ·  Ⓐ confirmar  ·  Ⓑ cancelar", 11, Estilo.TENUE, false);
        ayuda.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(-2, -2);
        lpa.topMargin = Estilo.dp(this, 14);
        panel.addView(ayuda, lpa);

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
        return apkId.isEmpty() || apkId.equals(Ajustes.obbId(this));
    }

    private void jugar() {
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
        mostrarDialogoImportar(alTerminarJugar, false);
    }

    private void mostrarDialogoImportar(final boolean alTerminarJugar, final boolean actualizacion) {
        if (importando) return;
        jugarTrasImportar = alTerminarJugar;
        String titulo = actualizacion
                ? "Actualizar datos OBB"
                : "Importar Crow Country (PC)";
        String mensaje = actualizacion
                ? "Esta nueva versión necesita actualizar los datos OBB desde tu archivo Crow Country.zip o carpeta de PC. Tus partidas y logros se conservarán."
                : "Selecciona directamente tu archivo Crow Country.zip (sin descomprimir), "
                  + "o una carpeta ya descomprimida que contenga Crow Country_Data. "
                  + "Se importa una sola vez.";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(titulo)
                .setMessage(mensaje)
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
        if (tiene) Estilo.pantallaCompleta(this);
    }
}
