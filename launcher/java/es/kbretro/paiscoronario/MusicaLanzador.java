package es.kbretro.paiscoronario;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.IOException;

/** Mantiene el tema principal sonando de forma continua entre las pantallas del lanzador
 *  (Lanzador, Opciones y Backup) y lo detiene al lanzar el juego o salir.
 *  Lee la pista desde los archivos locales importados por SAF (sin audio con copyright en la APK). */
final class MusicaLanzador {
    private static final String[] NOMBRES_PISTA = {
        "bso_tema.ogg", "bso_tema.mp3", "bso_tema.wav",
        "Crow Country - Main Theme.mp3", "Main Theme.mp3"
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
            bso.release();
            bso = null;
        }
    }

    private static void empezar(Context c) {
        if (bso != null || !Ajustes.musicaLanzador(c)) return;
        File dir = new File(c.getFilesDir(), "bso");
        File pista = null;
        for (String nombre : NOMBRES_PISTA) {
            File f = new File(dir, nombre);
            if (f.isFile() && f.length() > 1024) {
                pista = f;
                break;
            }
        }
        if (pista == null) return;
        try {
            bso = new MediaPlayer();
            bso.setDataSource(pista.getAbsolutePath());
            bso.setLooping(true);
            bso.setVolume(0.55f, 0.55f);
            bso.prepare();
            bso.start();
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("PaisCoronario", "BSO lanzador", e);
            parar();
        }
    }
}
