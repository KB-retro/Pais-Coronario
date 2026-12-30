package es.kbretro.paiscoronario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Copia de seguridad y restauración real en .zip de las partidas guardadas
 *  (carpeta Saves/ y archivos SmoothSave* en persistentDataPath), estilo Ferrari-Chic. */
public final class BackupActivity extends Activity {
    private static final int EXPORTAR = 2001;
    private static final int IMPORTAR = 2002;
    private TextView info;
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

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setBackground(Estilo.panel(this));
        int p = Estilo.dp(this, 20);
        panel.setPadding(p, p, p, p);

        FrameLayout cabecera = new FrameLayout(this);
        TextView titulo = Estilo.texto(this, Idioma.t(this, "Backup de partidas"), 22, Estilo.TEXTO, true);
        titulo.setShadowLayer(8, 0, 0, Estilo.CARMESI);
        titulo.setGravity(Gravity.CENTER);
        int padSide = Estilo.dp(this, 46);
        titulo.setPadding(padSide, 0, padSide, 0);
        cabecera.addView(titulo, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        btnVolver = Estilo.botonVolver(this, this::finish);
        btnVolver.setVisibility(Estilo.mostrarVolverTactil(this) ? View.VISIBLE : View.GONE);
        cabecera.addView(btnVolver, new FrameLayout.LayoutParams(
                Estilo.dp(this, 42), Estilo.dp(this, 34), Gravity.START | Gravity.CENTER_VERTICAL));
        panel.addView(cabecera, new LinearLayout.LayoutParams(-1, -2));

        info = Estilo.texto(this, "", 14, Estilo.TENUE, false);
        info.setGravity(Gravity.CENTER);
        info.setPadding(0, p / 2, 0, p / 2);
        panel.addView(info);

        Button exportar = Estilo.boton(this, Idioma.t(this, "Hacer copia (.zip)"), true);
        exportar.setOnClickListener(v -> {
            String nombre = "CrowCountry-partidas-"
                    + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date()) + ".zip";
            try {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/zip")
                        .putExtra(Intent.EXTRA_TITLE, nombre), EXPORTAR);
            } catch (Exception e) {
                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });

        Button importar = Estilo.boton(this, Idioma.t(this, "Restaurar una copia"), false);
        importar.setOnClickListener(v -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), IMPORTAR);
            } catch (Exception e) {
                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });

        Button volver = Estilo.boton(this, Idioma.t(this, "✕ Volver"), false);
        volver.setOnClickListener(v -> finish());

        for (Button x : new Button[] { exportar, importar, volver }) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Estilo.dp(this, 280), -2);
            lp.topMargin = Estilo.dp(this, 10);
            panel.addView(x, lp);
        }

        raiz.addView(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(raiz);
        Estilo.pantallaCompleta(this);
        resumen();
        exportar.requestFocus();
    }

    private void resumen() {
        int[] n = { 0 };
        long[] bytes = { 0 };
        contar(Ajustes.carpetaSaves(this), n, bytes);
        File[] raizFiles = Ajustes.carpetaPersistente(this).listFiles();
        if (raizFiles != null) {
            for (File f : raizFiles) {
                if (f.isFile() && f.getName().startsWith("SmoothSave")) {
                    n[0]++;
                    bytes[0] += f.length();
                }
            }
        }
        info.setText(n[0] == 0
                ? Idioma.t(this, "Todavía no hay partidas guardadas.")
                : n[0] + " (" + Math.max(1, bytes[0] / 1024) + " KB)");
    }

    private static void contar(File f, int[] n, long[] bytes) {
        if (f == null || !f.exists()) return;
        File[] hijos = f.listFiles();
        if (hijos == null) return;
        for (File h : hijos) {
            if (h.isDirectory()) contar(h, n, bytes);
            else {
                n[0]++;
                bytes[0] += h.length();
            }
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent datos) {
        super.onActivityResult(pedido, resultado, datos);
        if (resultado != RESULT_OK || datos == null || datos.getData() == null) return;
        final Uri uri = datos.getData();
        try {
            if (pedido == EXPORTAR) {
                exportar(uri);
                Toast.makeText(this, Idioma.t(this, "Copia guardada"), Toast.LENGTH_LONG).show();
                resumen();
            } else if (pedido == IMPORTAR) {
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(Idioma.t(this, "Restaurar copia"))
                        .setMessage(Idioma.t(this, "Se sustituyen las partidas actuales por las de la copia."))
                        .setPositiveButton(Idioma.t(this, "Restaurar"), (d, w) -> {
                            try {
                                int n = importar(uri);
                                Toast.makeText(this, Idioma.t(this, "Restaurar copia") + " (" + n + ")", Toast.LENGTH_LONG).show();
                            } catch (IOException e) {
                                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                            resumen();
                        })
                        .setNegativeButton(Idioma.t(this, "Cancelar"), null)
                        .show();
            }
        } catch (IOException e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void exportar(Uri uri) throws IOException {
        try (OutputStream o = getContentResolver().openOutputStream(uri);
             ZipOutputStream zip = new ZipOutputStream(o)) {
            if (o == null) throw new IOException("No se pudo abrir el archivo de salida.");
            anadir(zip, Ajustes.carpetaSaves(this), "Saves/");
            File[] raizFiles = Ajustes.carpetaPersistente(this).listFiles();
            if (raizFiles != null) {
                for (File f : raizFiles) {
                    if (f.isFile() && f.getName().startsWith("SmoothSave")) {
                        anadir(zip, f, f.getName());
                    }
                }
            }
            zip.finish();
        }
    }

    private static void anadir(ZipOutputStream zip, File f, String ruta) throws IOException {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] hijos = f.listFiles();
            if (hijos == null) return;
            for (File h : hijos) {
                anadir(zip, h, ruta + h.getName() + (h.isDirectory() ? "/" : ""));
            }
        } else {
            zip.putNextEntry(new ZipEntry(ruta));
            byte[] buf = new byte[16 * 1024];
            try (FileInputStream in = new FileInputStream(f)) {
                int n;
                while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
            }
            zip.closeEntry();
        }
    }

    private int importar(Uri uri) throws IOException {
        File base = Ajustes.carpetaPersistente(this);
        String baseCanon = base.getCanonicalPath() + File.separator;
        int restaurados = 0;
        byte[] buf = new byte[16 * 1024];
        try (InputStream raw = getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("No se pudo abrir la copia.");
            try (ZipInputStream zip = new ZipInputStream(raw)) {
                ZipEntry e;
                while ((e = zip.getNextEntry()) != null) {
                    if (e.isDirectory()) {
                        zip.closeEntry();
                        continue;
                    }
                    String nombre = e.getName().replace('\\', '/');
                    if (nombre.startsWith("Saves/") || nombre.startsWith("SmoothSave")) {
                        File destino = new File(base, nombre);
                        String canon = destino.getCanonicalPath();
                        if (!canon.startsWith(baseCanon)) {
                            throw new IOException("Ruta inválida en el ZIP: " + nombre);
                        }
                        File parent = destino.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (OutputStream out = new FileOutputStream(destino)) {
                            int n;
                            while ((n = zip.read(buf)) > 0) out.write(buf, 0, n);
                        }
                        restaurados++;
                    }
                    zip.closeEntry();
                }
            }
        }
        if (restaurados == 0) {
            throw new IOException("El ZIP no contiene archivos Saves/ ni SmoothSave.");
        }
        return restaurados;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean abajo = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BUTTON_A) {
            View v = getCurrentFocus();
            if (!abajo && v != null) v.performClick();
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
