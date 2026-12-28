package es.kbretro.paiscoronario;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/** Mantiene el tema principal sonando de forma continua entre las pantallas del lanzador
 *  (Lanzador, Opciones y Backup) y lo detiene al lanzar el juego o salir.
 *  Lee la pista extraída en filesDir/bso (sin audio con copyright en la APK). */
final class MusicaLanzador {
    private static final String[] NOMBRES_PRIORITARIOS = {
        "bso_tema.mp3", "bso_tema.ogg", "bso_tema.wav"
    };

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Runnable PARAR_DIFERIDO = MusicaLanzador::parar;
    private static int pantallasActivas;
    private static MediaPlayer bso;

    private MusicaLanzador() {}

    static void entrar(Context c) {
        UI.removeCallbacks(PARAR_DIFERIDO);
        pantallasActivas++;
        empezar(c.getApplicationContext());
    }

    static void salir() {
        pantallasActivas = Math.max(0, pantallasActivas - 1);
        if (pantallasActivas == 0) {
            UI.removeCallbacks(PARAR_DIFERIDO);
            UI.postDelayed(PARAR_DIFERIDO, 350);
        }
    }

    static void actualizar(Context c) {
        if (Ajustes.musicaLanzador(c)) {
            if (pantallasActivas > 0) empezar(c.getApplicationContext());
        } else {
            parar();
        }
    }

    static void parar() {
        UI.removeCallbacks(PARAR_DIFERIDO);
        if (bso != null) {
            try { bso.stop(); } catch (IllegalStateException ignored) {}
            try { bso.release(); } catch (RuntimeException ignored) {}
            bso = null;
        }
    }

    private static File buscarPista(File dir) {
        if (dir == null || !dir.isDirectory()) return null;
        for (String nombre : NOMBRES_PRIORITARIOS) {
            File f = new File(dir, nombre);
            if (f.isFile() && f.length() > 4096) return f;
        }
        File[] archivos = dir.listFiles();
        if (archivos == null) return null;
        Arrays.sort(archivos, Comparator.comparing(File::getName));
        for (File f : archivos) {
            if (!f.isFile() || f.length() <= 4096) continue;
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav")) {
                return f;
            }
        }
        return null;
    }

    private static void empezar(Context c) {
        if (!Ajustes.musicaLanzador(c)) return;
        if (bso != null) {
            // Si quedó parado o en mal estado, reanudar o recrear
            try {
                if (!bso.isPlaying()) bso.start();
                return;
            } catch (IllegalStateException e) {
                parar();
            }
        }
        File pista = buscarPista(Ajustes.carpetaBso(c));
        if (pista == null) return;
        try {
            bso = new MediaPlayer();
            bso.setOnErrorListener((mp, what, extra) -> {
                android.util.Log.w("CrowCountry", "BSO error " + what + "/" + extra);
                parar();
                if (pantallasActivas > 0) UI.postDelayed(() -> {
                    if (pantallasActivas > 0) empezar(c);
                }, 1000);
                return true;
            });
            bso.setDataSource(pista.getAbsolutePath());
            bso.setLooping(true);
            bso.setVolume(0.55f, 0.55f);
            bso.prepare();
            bso.start();
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("CrowCountry", "BSO lanzador", e);
            parar();
        }
    }
}
