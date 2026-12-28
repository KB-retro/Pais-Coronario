package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Locale;

/** Mantiene el tema principal sonando de forma continua entre las pantallas del lanzador
 *  (Lanzador, Opciones, Backup, Logros y Editor táctil) y lo detiene al lanzar el juego o salir.
 *  Lee la pista extraída en filesDir/bso (sin audio con copyright en la APK).
 *
 *  Usa IdentityHashMap por Activity en lugar de contador manual, gestión de AudioFocus,
 *  prepareAsync con FileDescriptor, bucle manual de respaldo y autorecuperación ante errores. */
final class MusicaLanzador {
    private static final String TAG = "CrowCountry";
    private static final float VOL_NORMAL = 0.55f;
    private static final float VOL_DUCK = 0.18f;
    private static final int MAX_REINTENTOS = 3;
    private static final long RETARDO_PARADA_MS = 450L;
    private static final long RETARDO_REINTENTO_MS = 800L;

    private static final String[] NOMBRES_PRIORITARIOS = {
        "bso_tema.mp3", "bso_tema.ogg", "bso_tema.wav", "bso_tema.m4a", "bso_tema.flac"
    };

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Runnable PARAR_DIFERIDO = MusicaLanzador::pararSiInactivo;
    private static final Runnable REINTENTAR = MusicaLanzador::ejecutarReintento;
    private static final IdentityHashMap<Activity, Boolean> ACTIVAS = new IdentityHashMap<>();

    private static Context appCtx;
    private static int pantallasAnonimas;
    private static MediaPlayer bso;
    private static String pistaActual;
    private static boolean preparando;
    private static boolean preparado;
    private static boolean pausadoPorFoco;
    private static int reintentos;
    private static AudioFocusRequest focusReq;

    private static final AudioAttributes AUDIO_ATTRS = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();

    private static final AudioManager.OnAudioFocusChangeListener FOCUS_LISTENER = change -> {
        synchronized (MusicaLanzador.class) {
            if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                if (bso != null && preparado) {
                    try {
                        if (bso.isPlaying()) {
                            bso.pause();
                            pausadoPorFoco = true;
                        }
                    } catch (IllegalStateException ignored) {}
                }
            } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                if (bso != null && preparado) {
                    try {
                        bso.setVolume(VOL_DUCK, VOL_DUCK);
                    } catch (IllegalStateException ignored) {}
                }
            } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                if (bso != null && preparado) {
                    try {
                        bso.setVolume(VOL_NORMAL, VOL_NORMAL);
                        if (pausadoPorFoco && hayPantallasActivas()
                                && appCtx != null && Ajustes.musicaLanzador(appCtx)) {
                            bso.start();
                            pausadoPorFoco = false;
                        }
                    } catch (RuntimeException e) {
                        Log.w(TAG, "BSO lanzador: fallo al recuperar foco", e);
                        if (appCtx != null && hayPantallasActivas() && Ajustes.musicaLanzador(appCtx)) {
                            empezar(appCtx, true);
                        }
                    }
                } else if (pausadoPorFoco && appCtx != null
                        && hayPantallasActivas() && Ajustes.musicaLanzador(appCtx)) {
                    empezar(appCtx, true);
                }
            } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
                liberarPlayerLocked();
                pausadoPorFoco = true;
            }
        }
    };

    private MusicaLanzador() {}

    private static boolean hayPantallasActivas() {
        return !ACTIVAS.isEmpty() || pantallasAnonimas > 0;
    }

    static synchronized void entrar(Context c) {
        if (c == null) return;
        appCtx = c.getApplicationContext();
        UI.removeCallbacks(PARAR_DIFERIDO);
        if (c instanceof Activity) {
            ACTIVAS.put((Activity) c, Boolean.TRUE);
        } else {
            pantallasAnonimas++;
        }
        reintentos = 0;
        empezar(appCtx, false);
    }

    static synchronized void asegurar(Context c) {
        if (c == null) return;
        appCtx = c.getApplicationContext();
        UI.removeCallbacks(PARAR_DIFERIDO);
        if (c instanceof Activity) {
            ACTIVAS.put((Activity) c, Boolean.TRUE);
        }
        if (Ajustes.musicaLanzador(appCtx)) {
            empezar(appCtx, false);
        }
    }

    static synchronized void salir(Activity a) {
        if (a != null) ACTIVAS.remove(a);
        if (!hayPantallasActivas()) {
            UI.removeCallbacks(PARAR_DIFERIDO);
            UI.postDelayed(PARAR_DIFERIDO, RETARDO_PARADA_MS);
        }
    }

    static synchronized void salir() {
        pantallasAnonimas = Math.max(0, pantallasAnonimas - 1);
        if (!hayPantallasActivas()) {
            UI.removeCallbacks(PARAR_DIFERIDO);
            UI.postDelayed(PARAR_DIFERIDO, RETARDO_PARADA_MS);
        }
    }

    static synchronized void recargar(Context c) {
        if (c != null) appCtx = c.getApplicationContext();
        parar();
        reintentos = 0;
        if (appCtx != null && hayPantallasActivas() && Ajustes.musicaLanzador(appCtx)) {
            empezar(appCtx, true);
        }
    }

    static synchronized void actualizar(Context c) {
        if (c == null) return;
        appCtx = c.getApplicationContext();
        if (Ajustes.musicaLanzador(appCtx)) {
            if (hayPantallasActivas()) empezar(appCtx, false);
        } else {
            parar();
        }
    }

    static synchronized void parar() {
        UI.removeCallbacks(PARAR_DIFERIDO);
        UI.removeCallbacks(REINTENTAR);
        liberarPlayerLocked();
        abandonarFocoLocked();
        pausadoPorFoco = false;
    }

    private static synchronized void pararSiInactivo() {
        if (!hayPantallasActivas()) {
            parar();
        }
    }

    private static synchronized void ejecutarReintento() {
        if (appCtx != null && hayPantallasActivas() && Ajustes.musicaLanzador(appCtx)) {
            empezar(appCtx, true);
        }
    }

    private static void liberarPlayerLocked() {
        MediaPlayer mp = bso;
        bso = null;
        pistaActual = null;
        preparando = false;
        preparado = false;
        if (mp != null) {
            try { mp.setOnPreparedListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnCompletionListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnErrorListener(null); } catch (RuntimeException ignored) {}
            try {
                if (mp.isPlaying()) mp.stop();
            } catch (IllegalStateException ignored) {}
            try { mp.reset(); } catch (IllegalStateException ignored) {}
            try { mp.release(); } catch (RuntimeException ignored) {}
        }
    }

    @SuppressWarnings("deprecation")
    private static void pedirFocoLocked(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (focusReq == null) {
                    focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                            .setAudioAttributes(AUDIO_ATTRS)
                            .setWillPauseWhenDucked(false)
                            .setOnAudioFocusChangeListener(FOCUS_LISTENER, UI)
                            .build();
                }
                am.requestAudioFocus(focusReq);
            } else {
                am.requestAudioFocus(FOCUS_LISTENER, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "BSO lanzador: no se pudo pedir foco de audio", e);
        }
    }

    @SuppressWarnings("deprecation")
    private static void abandonarFocoLocked() {
        if (appCtx == null) return;
        try {
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (focusReq != null) {
                    am.abandonAudioFocusRequest(focusReq);
                }
            } else {
                am.abandonAudioFocus(FOCUS_LISTENER);
            }
        } catch (RuntimeException ignored) {}
    }

    private static boolean esAudioSoportado(String nombreLower) {
        return nombreLower.endsWith(".mp3")
                || nombreLower.endsWith(".ogg")
                || nombreLower.endsWith(".wav")
                || nombreLower.endsWith(".m4a")
                || nombreLower.endsWith(".flac");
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
            if (esAudioSoportado(n)) return f;
        }
        return null;
    }

    private static synchronized void empezar(Context c, boolean forzar) {
        if (c == null) return;
        appCtx = c.getApplicationContext();
        if (!Ajustes.musicaLanzador(appCtx)) {
            parar();
            return;
        }
        File pista = buscarPista(Ajustes.carpetaBso(appCtx));
        if (pista == null) {
            Log.w(TAG, "BSO lanzador: no hay pista en " + Ajustes.carpetaBso(appCtx));
            return;
        }
        String ruta = pista.getAbsolutePath();

        if (!forzar && bso != null && ruta.equals(pistaActual)) {
            if (preparando) return;
            if (preparado) {
                try {
                    if (bso.isPlaying()) {
                        bso.setVolume(VOL_NORMAL, VOL_NORMAL);
                        pausadoPorFoco = false;
                        return;
                    }
                    pedirFocoLocked(appCtx);
                    bso.setVolume(VOL_NORMAL, VOL_NORMAL);
                    bso.start();
                    pausadoPorFoco = false;
                    return;
                } catch (RuntimeException e) {
                    Log.w(TAG, "BSO lanzador: reiniciando player tras estado inválido", e);
                }
            }
        }

        UI.removeCallbacks(REINTENTAR);
        liberarPlayerLocked();
        pedirFocoLocked(appCtx);

        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(AUDIO_ATTRS);
            mp.setLooping(true);
            mp.setVolume(VOL_NORMAL, VOL_NORMAL);
            try (FileInputStream fis = new FileInputStream(pista)) {
                mp.setDataSource(fis.getFD());
            }
            mp.setOnPreparedListener(player -> {
                synchronized (MusicaLanzador.class) {
                    if (player != bso) {
                        try { player.release(); } catch (RuntimeException ignored) {}
                        return;
                    }
                    preparando = false;
                    preparado = true;
                    reintentos = 0;
                    pausadoPorFoco = false;
                    if (hayPantallasActivas() && appCtx != null && Ajustes.musicaLanzador(appCtx)) {
                        try {
                            player.setVolume(VOL_NORMAL, VOL_NORMAL);
                            player.start();
                        } catch (RuntimeException e) {
                            Log.w(TAG, "BSO lanzador: fallo al iniciar tras preparar", e);
                            liberarPlayerLocked();
                            programarReintentoLocked();
                        }
                    } else {
                        parar();
                    }
                }
            });
            mp.setOnCompletionListener(player -> {
                synchronized (MusicaLanzador.class) {
                    if (player != bso || !hayPantallasActivas()
                            || appCtx == null || !Ajustes.musicaLanzador(appCtx)) {
                        return;
                    }
                    try {
                        player.seekTo(0);
                        player.start();
                    } catch (RuntimeException e) {
                        Log.w(TAG, "BSO lanzador: fallo en bucle manual", e);
                        liberarPlayerLocked();
                        programarReintentoLocked();
                    }
                }
            });
            mp.setOnErrorListener((player, what, extra) -> {
                synchronized (MusicaLanzador.class) {
                    Log.w(TAG, "BSO lanzador: error MediaPlayer what=" + what + " extra=" + extra);
                    if (player == bso) {
                        liberarPlayerLocked();
                    } else {
                        try { player.release(); } catch (RuntimeException ignored) {}
                    }
                    programarReintentoLocked();
                }
                return true;
            });

            bso = mp;
            pistaActual = ruta;
            preparando = true;
            preparado = false;
            pausadoPorFoco = false;
            mp.prepareAsync();
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "BSO lanzador: fallo preparando " + ruta, e);
            try { mp.release(); } catch (RuntimeException ignored) {}
            if (bso == mp) liberarPlayerLocked();
            programarReintentoLocked();
        }
    }

    private static void programarReintentoLocked() {
        if (appCtx != null && hayPantallasActivas() && Ajustes.musicaLanzador(appCtx)
                && reintentos < MAX_REINTENTOS) {
            reintentos++;
            UI.removeCallbacks(REINTENTAR);
            UI.postDelayed(REINTENTAR, RETARDO_REINTENTO_MS);
        }
    }
}
