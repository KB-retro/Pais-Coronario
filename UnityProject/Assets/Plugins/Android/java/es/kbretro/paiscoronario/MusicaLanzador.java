package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Mantiene el tema principal sonando de forma continua entre las pantallas del lanzador
 *  (Lanzador, Opciones, Backup, Logros y Editor táctil) y lo detiene al lanzar el juego o salir.
 *  Lee la pista extraída en filesDir/bso (sin audio con copyright en la APK). */
final class MusicaLanzador {
    private static final String[] NOMBRES_PRIORITARIOS = {
        "bso_tema.mp3", "bso_tema.ogg", "bso_tema.wav", "bso_tema.m4a", "bso_tema.flac"
    };
    private static final int MAX_REINTENTOS = 3;
    private static final long RETARDO_REINTENTO_MS = 900L;
    private static final long RETARDO_VERIFICACION_MS = 650L;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final IdentityHashMap<Activity, Boolean> ACTIVAS = new IdentityHashMap<>();
    private static int pantallasAnonimas;
    private static volatile MediaPlayer bso;
    private static volatile String pistaActual;
    private static volatile long pistaBytes;
    private static volatile String ultimoEstado = "";
    private static volatile Context appContext;
    private static int reintentos;
    private static boolean yaVerificado;

    private static final Runnable PARAR_DIFERIDO = MusicaLanzador::parar;
    private static final Runnable REINTENTAR_BSO = () -> {
        Context c = appContext;
        if (c != null && hayPantallaActiva() && Ajustes.musicaLanzador(c)) {
            empezar(c);
        }
    };
    private static final Runnable VERIFICAR_REPRODUCCION = () -> {
        Context c = appContext;
        if (c == null || !hayPantallaActiva() || !Ajustes.musicaLanzador(c) || yaVerificado) {
            return;
        }
        boolean sonando = false;
        MediaPlayer mp = bso;
        if (mp != null) {
            try {
                sonando = mp.isPlaying();
            } catch (IllegalStateException ignored) {
                sonando = false;
            }
        }
        if (!sonando) {
            yaVerificado = true;
            android.util.Log.w("CrowCountry", "BSO no arrancó tras 650ms; recreando MediaPlayer");
            pararInterno();
            empezar(c);
        }
    };

    private MusicaLanzador() {}

    private static boolean hayPantallaActiva() {
        return !ACTIVAS.isEmpty() || pantallasAnonimas > 0;
    }

    private static void programarParadaSiInactiva() {
        if (!hayPantallaActiva()) {
            UI.removeCallbacks(PARAR_DIFERIDO);
            UI.postDelayed(PARAR_DIFERIDO, 350L);
        }
    }

    private static AudioAttributes crearAudioAttributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
    }

    private static String infoVolumen(Context c) {
        if (c == null) return "?/?";
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int vol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                return vol + "/" + max;
            }
        } catch (RuntimeException ignored) {}
        return "?/?";
    }

    private static void prepararDesdeArchivo(Context app, MediaPlayer mp, File pista) throws IOException {
        mp.setAudioAttributes(crearAudioAttributes());
        try {
            mp.setDataSource(pista.getAbsolutePath());
            mp.prepare();
            return;
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("CrowCountry", "BSO path falló (" + pista.getName() + "), probando FD síncrono", e);
        }
        try {
            mp.reset();
            mp.setAudioAttributes(crearAudioAttributes());
            try (FileInputStream fis = new FileInputStream(pista)) {
                mp.setDataSource(fis.getFD());
                mp.prepare();
            }
            return;
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("CrowCountry", "BSO FD falló (" + pista.getName() + "), probando Uri.fromFile", e);
        }
        mp.reset();
        mp.setAudioAttributes(crearAudioAttributes());
        mp.setDataSource(app, Uri.fromFile(pista));
        mp.prepare();
    }

    static boolean estaSonando() {
        MediaPlayer mp = bso;
        if (mp == null) return false;
        try {
            return mp.isPlaying();
        } catch (IllegalStateException ignored) {
            return false;
        }
    }

    static void entrar(Context c) {
        if (c == null) return;
        UI.removeCallbacks(PARAR_DIFERIDO);
        Context app = c.getApplicationContext();
        appContext = app;
        if (c instanceof Activity) {
            ACTIVAS.put((Activity) c, Boolean.TRUE);
        } else {
            pantallasAnonimas++;
        }
        reintentos = 0;
        yaVerificado = false;
        empezar(app);
    }

    static void asegurar(Context c) {
        if (c == null) return;
        UI.removeCallbacks(PARAR_DIFERIDO);
        Context app = c.getApplicationContext();
        appContext = app;
        if (c instanceof Activity) {
            ACTIVAS.put((Activity) c, Boolean.TRUE);
        }
        if (hayPantallaActiva()) {
            empezar(app);
        }
    }

    static void salir(Activity a) {
        if (a != null) {
            ACTIVAS.remove(a);
        } else {
            pantallasAnonimas = Math.max(0, pantallasAnonimas - 1);
        }
        programarParadaSiInactiva();
    }

    static void salir() {
        pantallasAnonimas = Math.max(0, pantallasAnonimas - 1);
        programarParadaSiInactiva();
    }

    static void recargar(Context c) {
        reintentos = 0;
        yaVerificado = false;
        pararInterno();
        if (c != null && hayPantallaActiva() && Ajustes.musicaLanzador(c)) {
            appContext = c.getApplicationContext();
            empezar(appContext);
        }
    }

    static void actualizar(Context c) {
        if (c == null) return;
        appContext = c.getApplicationContext();
        if (Ajustes.musicaLanzador(c)) {
            reintentos = 0;
            yaVerificado = false;
            if (hayPantallaActiva()) empezar(appContext);
        } else {
            ultimoEstado = "BSO: desactivada";
            parar();
        }
    }

    static void parar() {
        UI.removeCallbacks(PARAR_DIFERIDO);
        UI.removeCallbacks(REINTENTAR_BSO);
        UI.removeCallbacks(VERIFICAR_REPRODUCCION);
        pararInterno();
    }

    private static void pararInterno() {
        UI.removeCallbacks(VERIFICAR_REPRODUCCION);
        MediaPlayer mp = bso;
        bso = null;
        pistaActual = null;
        pistaBytes = 0L;
        if (mp != null) {
            try { mp.setOnErrorListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnCompletionListener(null); } catch (RuntimeException ignored) {}
            try { mp.stop(); } catch (IllegalStateException ignored) {}
            try { mp.release(); } catch (RuntimeException ignored) {}
        }
    }

    static String estado(Context c) {
        if (c != null && !Ajustes.musicaLanzador(c)) {
            return Idioma.t(c, "BSO: desactivada");
        }
        String volInfo = infoVolumen(c);
        MediaPlayer mp = bso;
        if (mp != null) {
            try {
                if (mp.isPlaying()) {
                    long kb = Math.max(1L, pistaBytes / 1024L);
                    int pos = 0;
                    try { pos = mp.getCurrentPosition(); } catch (IllegalStateException ignored) {}
                    return Idioma.t(c, "BSO: sonando") + " (" + (pistaActual != null ? pistaActual : "?")
                            + " · " + kb + " KB · pos " + pos + "ms · vol " + volInfo + ")";
                }
            } catch (IllegalStateException ignored) {}
        }
        List<File> pistas = c != null ? buscarPistas(Ajustes.carpetaBso(c)) : new ArrayList<>();
        if (pistas.isEmpty()) {
            return Idioma.t(c, "BSO: sin pista en almacenamiento (reimporta tu ZIP/carpeta con la banda sonora)");
        }
        if (ultimoEstado != null && !ultimoEstado.isEmpty()) {
            String msg = ultimoEstado;
            if (msg.startsWith("BSO: error")) {
                msg = Idioma.t(c, "BSO: error") + msg.substring("BSO: error".length());
            } else if (msg.startsWith("BSO: sonando")) {
                msg = Idioma.t(c, "BSO: sonando") + msg.substring("BSO: sonando".length());
            } else if (msg.startsWith("BSO: desactivada")) {
                msg = Idioma.t(c, "BSO: desactivada");
            }
            return msg + " · vol " + volInfo;
        }
        return Idioma.t(c, "BSO: en espera") + " (" + pistas.size() + " · vol " + volInfo + ")";
    }

    private static boolean esAudioSoportado(File f) {
        if (f == null || !f.isFile() || f.length() <= 4096) return false;
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav")
                || n.endsWith(".m4a") || n.endsWith(".flac");
    }

    private static List<File> buscarPistas(File dir) {
        List<File> salida = new ArrayList<>();
        if (dir == null || !dir.isDirectory()) return salida;
        Set<String> vistas = new LinkedHashSet<>();
        for (String nombre : NOMBRES_PRIORITARIOS) {
            File f = new File(dir, nombre);
            if (f.isFile() && f.length() > 4096 && vistas.add(f.getAbsolutePath())) {
                salida.add(f);
            }
        }
        File[] archivos = dir.listFiles();
        if (archivos != null) {
            Arrays.sort(archivos, Comparator.comparing(File::getName));
            for (File f : archivos) {
                if (esAudioSoportado(f) && vistas.add(f.getAbsolutePath())) {
                    salida.add(f);
                }
            }
        }
        return salida;
    }

    private static void empezar(Context c) {
        if (c == null) return;
        Context app = c.getApplicationContext();
        appContext = app;
        if (!Ajustes.musicaLanzador(app)) {
            ultimoEstado = "BSO: desactivada";
            return;
        }
        MediaPlayer actual = bso;
        if (actual != null) {
            try {
                if (!actual.isPlaying()) {
                    actual.start();
                    actual.setVolume(0.55f, 0.55f);
                    UI.removeCallbacks(VERIFICAR_REPRODUCCION);
                    UI.postDelayed(VERIFICAR_REPRODUCCION, RETARDO_VERIFICACION_MS);
                }
                ultimoEstado = "BSO: sonando (" + (pistaActual != null ? pistaActual : "?") + ")";
                return;
            } catch (IllegalStateException e) {
                pararInterno();
            }
        }

        List<File> pistas = buscarPistas(Ajustes.carpetaBso(app));
        if (pistas.isEmpty()) {
            ultimoEstado = "BSO: sin pista en almacenamiento (reimporta tu ZIP/carpeta con la banda sonora)";
            return;
        }

        String ultimoError = null;
        for (File pista : pistas) {
            MediaPlayer mp = null;
            try {
                mp = new MediaPlayer();
                final MediaPlayer refMp = mp;
                mp.setOnCompletionListener(player -> {
                    if (player == bso && hayPantallaActiva() && Ajustes.musicaLanzador(app)) {
                        try {
                            player.seekTo(0);
                            player.start();
                        } catch (IllegalStateException ignored) {}
                    }
                });
                mp.setOnErrorListener((player, what, extra) -> {
                    android.util.Log.w("CrowCountry", "BSO error " + what + "/" + extra);
                    if (player == refMp && player == bso) {
                        ultimoEstado = "BSO: error (" + what + "/" + extra + ")";
                        pararInterno();
                        if (hayPantallaActiva() && Ajustes.musicaLanzador(app) && reintentos < MAX_REINTENTOS) {
                            reintentos++;
                            UI.removeCallbacks(REINTENTAR_BSO);
                            UI.postDelayed(REINTENTAR_BSO, RETARDO_REINTENTO_MS);
                        }
                    }
                    return true;
                });
                // Orden seguro para MediaTek/NuPlayer (Android 14): prepare() síncrono ANTES de setLooping/setVolume
                prepararDesdeArchivo(app, mp, pista);
                mp.setLooping(true);
                mp.setVolume(0.55f, 0.55f);
                mp.start();
                mp.setVolume(0.55f, 0.55f);
                bso = mp;
                pistaActual = pista.getName();
                pistaBytes = pista.length();
                reintentos = 0;
                ultimoEstado = "BSO: sonando (" + pistaActual + ")";
                UI.removeCallbacks(VERIFICAR_REPRODUCCION);
                UI.postDelayed(VERIFICAR_REPRODUCCION, RETARDO_VERIFICACION_MS);
                return;
            } catch (IOException | RuntimeException e) {
                ultimoError = pista.getName() + ": " + e.getClass().getSimpleName();
                android.util.Log.w("CrowCountry", "BSO lanzador (" + pista.getName() + ")", e);
                if (mp != null) {
                    try { mp.release(); } catch (RuntimeException ignored) {}
                }
            }
        }
        ultimoEstado = "BSO: error (" + (ultimoError != null ? ultimoError : "no reproducible") + ")";
    }
}
