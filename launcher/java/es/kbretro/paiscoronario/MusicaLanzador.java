package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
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
 *
 *  Motor principal: MediaExtractor + MediaCodec + AudioTrack PCM 16-bit (USAGE_GAME),
 *  la misma ruta de audio HAL que Unity/FMOD, para evitar los fallos de NuPlayer y
 *  audio-offload en MediaTek/Android 14 (RG477M).
 *  Respaldo automático: MediaPlayer manteniendo abierto su FileInputStream hasta parar(). */
final class MusicaLanzador {
    private static final String[] NOMBRES_PRIORITARIOS = {
        "bso_tema.mp3", "bso_tema.ogg", "bso_tema.wav", "bso_tema.m4a", "bso_tema.flac"
    };
    private static final float VOLUMEN_BSO = 0.55f;
    private static final long RETARDO_PARADA_MS = 350L;
    private static final long RETARDO_REINTENTO_MS = 900L;
    private static final int MAX_REINTENTOS = 2;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();
    private static final IdentityHashMap<Activity, Boolean> ACTIVAS = new IdentityHashMap<>();
    private static int pantallasAnonimas;
    private static volatile int generacion;

    private static volatile Context appContext;
    private static volatile String pistaActual;
    private static volatile long pistaBytes;
    private static volatile String ultimoEstado = "";
    private static volatile String motorActivo = "";
    private static volatile long inicioMs;

    // Estado del motor PCM (MediaExtractor + MediaCodec + AudioTrack)
    private static volatile Thread pcmHilo;
    private static volatile AudioTrack pcmTrackActivo;
    private static volatile boolean pcmEjecutando;
    private static volatile boolean pcmActivo;
    private static volatile long pcmFramesEscritos;
    private static volatile int pcmSampleRate;
    private static volatile int pcmChannels;
    private static int reintentos;

    // Estado del respaldo MediaPlayer (mantiene FileInputStream vivo mientras suena)
    private static volatile MediaPlayer mpRespaldo;
    private static volatile FileInputStream mpFis;

    // AudioFocus
    private static AudioManager audioManager;
    private static AudioFocusRequest focusRequest;
    private static final AudioManager.OnAudioFocusChangeListener FOCUS_LISTENER = change -> {
        // No matar la BSO por pérdidas transitorias breves en consolas Android
    };

    private static final Runnable PARAR_DIFERIDO = MusicaLanzador::parar;
    private static final Runnable REINTENTAR_BSO = () -> {
        Context c = appContext;
        if (c != null && hayPantallaActiva() && Ajustes.musicaLanzador(c)) {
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
            UI.postDelayed(PARAR_DIFERIDO, RETARDO_PARADA_MS);
        }
    }

    private static AudioAttributes crearAudioAttributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
    }

    @SuppressWarnings("deprecation")
    private static void pedirFocoAudio(Context app) {
        try {
            if (audioManager == null) {
                audioManager = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            }
            if (audioManager == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                if (focusRequest == null) {
                    focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                            .setAudioAttributes(crearAudioAttributes())
                            .setOnAudioFocusChangeListener(FOCUS_LISTENER)
                            .build();
                }
                audioManager.requestAudioFocus(focusRequest);
            } else {
                audioManager.requestAudioFocus(FOCUS_LISTENER, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
        } catch (RuntimeException ignored) {}
    }

    @SuppressWarnings("deprecation")
    private static void liberarFocoAudio() {
        try {
            if (audioManager == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                if (focusRequest != null) {
                    audioManager.abandonAudioFocusRequest(focusRequest);
                }
            } else {
                audioManager.abandonAudioFocus(FOCUS_LISTENER);
            }
        } catch (RuntimeException ignored) {}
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

    static boolean hayPista(Context c) {
        return c != null && !buscarPistas(Ajustes.carpetaBso(c)).isEmpty();
    }

    static boolean estaSonando() {
        if (pcmActivo && pcmEjecutando) {
            if (pcmFramesEscritos > 0L) return true;
            if (SystemClock.uptimeMillis() - inicioMs < 1500L) return true;
        }
        MediaPlayer mp = mpRespaldo;
        if (mp != null) {
            try {
                return mp.isPlaying();
            } catch (IllegalStateException ignored) {
                return false;
            }
        }
        return false;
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
        pararInterno(true);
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
            if (hayPantallaActiva()) empezar(appContext);
        } else {
            ultimoEstado = "BSO: desactivada";
            parar();
        }
    }

    static void parar() {
        UI.removeCallbacks(PARAR_DIFERIDO);
        UI.removeCallbacks(REINTENTAR_BSO);
        pararInterno(true);
    }

    private static void cerrarMediaPlayerLocked() {
        MediaPlayer mp = mpRespaldo;
        mpRespaldo = null;
        if (mp != null) {
            try { mp.setOnErrorListener(null); } catch (RuntimeException ignored) {}
            try { mp.setOnCompletionListener(null); } catch (RuntimeException ignored) {}
            try { mp.stop(); } catch (IllegalStateException ignored) {}
            try { mp.release(); } catch (RuntimeException ignored) {}
        }
        FileInputStream fis = mpFis;
        mpFis = null;
        if (fis != null) {
            try { fis.close(); } catch (IOException ignored) {}
        }
    }

    private static void pararInterno(boolean liberarFoco) {
        AudioTrack tr;
        Thread t;
        synchronized (LOCK) {
            generacion++;
            // 1) Parar hilo PCM
            pcmEjecutando = false;
            pcmActivo = false;
            tr = pcmTrackActivo;
            pcmTrackActivo = null;
            t = pcmHilo;
            pcmHilo = null;
            // 2) Parar respaldo MediaPlayer y cerrar su FileInputStream
            cerrarMediaPlayerLocked();
            motorActivo = "";
            pcmFramesEscritos = 0L;
        }
        if (tr != null) {
            liberarAudioTrack(tr);
        }
        if (t != null) {
            t.interrupt();
        }
        if (liberarFoco) {
            liberarFocoAudio();
        }
    }

    static String estado(Context c) {
        if (c != null && !Ajustes.musicaLanzador(c)) {
            return Idioma.t(c, "BSO: desactivada");
        }
        String volInfo = infoVolumen(c);
        long kb = Math.max(1L, pistaBytes / 1024L);
        if (pcmActivo && pcmEjecutando && pcmFramesEscritos > 0L) {
            int seg = pcmSampleRate > 0 ? (int) (pcmFramesEscritos / pcmSampleRate) : 0;
            return Idioma.t(c, "BSO: sonando") + " [PCM " + pcmSampleRate + "Hz " + pcmChannels + "ch · "
                    + (pistaActual != null ? pistaActual : "?") + " · " + kb + " KB · "
                    + seg + "s · vol " + volInfo + "]";
        }
        MediaPlayer mp = mpRespaldo;
        if (mp != null) {
            try {
                if (mp.isPlaying()) {
                    int seg = 0;
                    try { seg = mp.getCurrentPosition() / 1000; } catch (IllegalStateException ignored) {}
                    return Idioma.t(c, "BSO: sonando") + " [MP · " + (pistaActual != null ? pistaActual : "?")
                            + " · " + kb + " KB · " + seg + "s · vol " + volInfo + "]";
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
        if (f == null || !f.isFile() || f.length() <= 4096L) return false;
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
            if (f.isFile() && f.length() > 4096L && vistas.add(f.getAbsolutePath())) {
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
        // Ya reproduciéndose por PCM
        if (pcmActivo && pcmEjecutando) {
            Thread t = pcmHilo;
            if (t != null && t.isAlive()) {
                return;
            }
        }
        // Ya reproduciéndose por respaldo MediaPlayer
        MediaPlayer actual = mpRespaldo;
        if (actual != null) {
            try {
                if (!actual.isPlaying()) {
                    actual.start();
                    actual.setVolume(VOLUMEN_BSO, VOLUMEN_BSO);
                }
                ultimoEstado = "BSO: sonando [MP · " + (pistaActual != null ? pistaActual : "?") + "]";
                return;
            } catch (IllegalStateException e) {
                pararInterno(false);
            }
        }

        List<File> pistas = buscarPistas(Ajustes.carpetaBso(app));
        if (pistas.isEmpty()) {
            ultimoEstado = "BSO: sin pista en almacenamiento (reimporta tu ZIP/carpeta con la banda sonora)";
            return;
        }

        pedirFocoAudio(app);
        arrancarHiloPcm(app, pistas);
    }

    private static void arrancarHiloPcm(final Context app, final List<File> pistas) {
        final int miGen;
        final Thread hilo;
        pararInterno(false);
        synchronized (LOCK) {
            miGen = generacion;
            final File primera = pistas.get(0);
            pistaActual = primera.getName();
            pistaBytes = primera.length();
            pcmFramesEscritos = 0L;
            pcmSampleRate = 0;
            pcmChannels = 0;
            inicioMs = SystemClock.uptimeMillis();
            motorActivo = "PCM";
            ultimoEstado = "BSO: iniciando PCM (" + pistaActual + ")";
            pcmEjecutando = true;
            pcmActivo = true;

            hilo = new Thread(() -> {
                String errPcm = null;
                try {
                    for (File pista : pistas) {
                        if (miGen != generacion || !pcmEjecutando || Thread.currentThread().isInterrupted()) return;
                        try {
                            synchronized (LOCK) {
                                if (miGen != generacion) return;
                                pistaActual = pista.getName();
                                pistaBytes = pista.length();
                                pcmActivo = true;
                            }
                            reproducirPcmLoop(pista, miGen);
                            return;
                        } catch (Throwable e) {
                            if (miGen != generacion) return;
                            errPcm = pista.getName() + ": " + e.getClass().getSimpleName()
                                    + (e.getMessage() != null ? " (" + e.getMessage() + ")" : "");
                            android.util.Log.w("CrowCountry", "BSO PCM falló: " + errPcm, e);
                        }
                    }
                    if (miGen != generacion || !pcmEjecutando) return;
                    final String fallo = errPcm;
                    UI.post(() -> {
                        if (miGen != generacion || !hayPantallaActiva() || !Ajustes.musicaLanzador(app)) return;
                        android.util.Log.w("CrowCountry", "BSO PCM no disponible, intentando respaldo MediaPlayer");
                        arrancarRespaldoMediaPlayer(app, pistas, fallo, miGen);
                    });
                } finally {
                    synchronized (LOCK) {
                        if (miGen == generacion) {
                            pcmActivo = false;
                        }
                    }
                }
            }, "bso-pcm");
            hilo.setDaemon(true);
            hilo.setPriority(Thread.NORM_PRIORITY);
            pcmHilo = hilo;
        }
        hilo.start();
    }

    private static AudioTrack crearAudioTrack(int sampleRate, int channels) {
        int outCh = channels <= 1 ? 1 : 2;
        int chMask = outCh == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        int minBuf = AudioTrack.getMinBufferSize(sampleRate, chMask, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) minBuf = sampleRate * outCh * 2 / 5;
        int bufSize = Math.max(minBuf * 3, sampleRate * outCh * 2 / 4);
        AudioFormat fmt = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(chMask)
                .build();
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(crearAudioAttributes())
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            throw new IllegalStateException("AudioTrack no inicializado (" + sampleRate + "Hz " + outCh + "ch)");
        }
        track.setVolume(1.0f);
        track.play();
        pcmSampleRate = sampleRate;
        pcmChannels = outCh;
        return track;
    }

    private static void liberarAudioTrack(AudioTrack track) {
        if (track == null) return;
        try { track.pause(); } catch (IllegalStateException ignored) {}
        try { track.flush(); } catch (IllegalStateException ignored) {}
        try { track.stop(); } catch (IllegalStateException ignored) {}
        try { track.release(); } catch (RuntimeException ignored) {}
    }

    /** Copia muestras PCM 16-bit LE aplicando volumen por software y downmix a estéreo si >2ch. */
    private static int prepararPcm16(byte[] src, int srcLen, byte[] dst, int srcCh, float gain) {
        int frameBytesIn = Math.max(2, srcCh * 2);
        int frames = srcLen / frameBytesIn;
        if (srcCh <= 2) {
            int outBytes = frames * frameBytesIn;
            for (int i = 0; i + 1 < outBytes; i += 2) {
                short s = (short) ((src[i] & 0xFF) | (src[i + 1] << 8));
                int v = Math.round(s * gain);
                if (v > 32767) v = 32767;
                else if (v < -32768) v = -32768;
                dst[i] = (byte) (v & 0xFF);
                dst[i + 1] = (byte) ((v >> 8) & 0xFF);
            }
            return outBytes;
        }
        // Downmix básico (>2 canales -> estéreo)
        int outPos = 0;
        for (int f = 0; f < frames; f++) {
            int off = f * frameBytesIn;
            short l = (short) ((src[off] & 0xFF) | (src[off + 1] << 8));
            short r = (short) ((src[off + 2] & 0xFF) | (src[off + 3] << 8));
            int vl = Math.round(l * gain);
            int vr = Math.round(r * gain);
            if (vl > 32767) vl = 32767; else if (vl < -32768) vl = -32768;
            if (vr > 32767) vr = 32767; else if (vr < -32768) vr = -32768;
            dst[outPos++] = (byte) (vl & 0xFF);
            dst[outPos++] = (byte) ((vl >> 8) & 0xFF);
            dst[outPos++] = (byte) (vr & 0xFF);
            dst[outPos++] = (byte) ((vr >> 8) & 0xFF);
        }
        return outPos;
    }

    private static void verificarPcm16(MediaFormat fmt) throws IOException {
        if (Build.VERSION.SDK_INT >= 24 && fmt != null && fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            int enc = fmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
            if (enc != AudioFormat.ENCODING_PCM_16BIT) {
                throw new IOException("PCM encoding no soportado: " + enc);
            }
        }
    }

    private static void reproducirPcmLoop(File pista, int miGen) throws IOException {
        FileInputStream fis = null;
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        AudioTrack track = null;
        try {
            fis = new FileInputStream(pista);
            extractor = new MediaExtractor();
            extractor.setDataSource(fis.getFD());

            int audioTrackIdx = -1;
            MediaFormat format = null;
            String mime = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) {
                    audioTrackIdx = i;
                    format = f;
                    mime = m;
                    break;
                }
            }
            if (audioTrackIdx < 0 || format == null || mime == null) {
                throw new IOException("sin pista de audio");
            }
            extractor.selectTrack(audioTrackIdx);

            int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            if (sampleRate < 8000 || sampleRate > 192000) sampleRate = 44100;
            if (channels < 1 || channels > 8) channels = 2;

            byte[] rawBuf = new byte[16384];
            byte[] outBuf = new byte[16384];
            long framesVuelta = 0L;

            if ("audio/raw".equalsIgnoreCase(mime)) {
                verificarPcm16(format);
                track = crearAudioTrack(sampleRate, channels);
                synchronized (LOCK) {
                    if (miGen != generacion) {
                        return;
                    }
                    pcmTrackActivo = track;
                }
                int maxIn = format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)
                        ? format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 16384;
                ByteBuffer bb = ByteBuffer.allocateDirect(Math.max(16384, Math.min(maxIn, 256 * 1024)));
                int outCh = channels <= 1 ? 1 : 2;
                while (miGen == generacion && pcmEjecutando && !Thread.currentThread().isInterrupted()) {
                    bb.clear();
                    int read = extractor.readSampleData(bb, 0);
                    if (read < 0) {
                        if (framesVuelta == 0L) {
                            throw new IOException("EOF sin muestras PCM");
                        }
                        framesVuelta = 0L;
                        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        continue;
                    }
                    if (read > rawBuf.length) {
                        rawBuf = new byte[read];
                        outBuf = new byte[read];
                    }
                    bb.position(0);
                    bb.get(rawBuf, 0, read);
                    int outLen = prepararPcm16(rawBuf, read, outBuf, channels, VOLUMEN_BSO);
                    if (outLen > 0) {
                        int written = track.write(outBuf, 0, outLen);
                        if (written < 0) {
                            throw new IOException("AudioTrack.write=" + written);
                        }
                        if (written > 0) {
                            int f = written / (outCh * 2);
                            pcmFramesEscritos += f;
                            framesVuelta += f;
                        }
                    }
                    extractor.advance();
                }
                return;
            }

            // Formatos comprimidos (MP3, OGG Vorbis, M4A/AAC, FLAC, Opus...)
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputEof = false;
            int outCh = channels <= 1 ? 1 : 2;

            while (miGen == generacion && pcmEjecutando && !Thread.currentThread().isInterrupted()) {
                if (!inputEof) {
                    int inIdx = codec.dequeueInputBuffer(10_000L);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        if (inBuf != null) {
                            inBuf.clear();
                            int sampleSize = extractor.readSampleData(inBuf, 0);
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputEof = true;
                            } else {
                                long pts = extractor.getSampleTime();
                                codec.queueInputBuffer(inIdx, 0, sampleSize, Math.max(0L, pts), 0);
                                extractor.advance();
                            }
                        }
                    }
                }

                int outIdx = codec.dequeueOutputBuffer(info, 10_000L);
                if (outIdx >= 0) {
                    ByteBuffer decBuf = codec.getOutputBuffer(outIdx);
                    if (decBuf != null && info.size > 0 && miGen == generacion && pcmEjecutando) {
                        if (track == null) {
                            MediaFormat outFmt = codec.getOutputFormat();
                            verificarPcm16(outFmt);
                            int outSr = outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                                    ? outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : sampleRate;
                            int outChannels = outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                                    ? outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : channels;
                            if (outSr >= 8000 && outSr <= 192000) sampleRate = outSr;
                            if (outChannels >= 1 && outChannels <= 8) channels = outChannels;
                            outCh = channels <= 1 ? 1 : 2;
                            track = crearAudioTrack(sampleRate, channels);
                            synchronized (LOCK) {
                                if (miGen != generacion) {
                                    codec.releaseOutputBuffer(outIdx, false);
                                    return;
                                }
                                pcmTrackActivo = track;
                            }
                        }
                        if (info.size > rawBuf.length) {
                            rawBuf = new byte[info.size];
                            outBuf = new byte[info.size];
                        }
                        decBuf.position(info.offset);
                        decBuf.limit(info.offset + info.size);
                        decBuf.get(rawBuf, 0, info.size);
                        int outLen = prepararPcm16(rawBuf, info.size, outBuf, channels, VOLUMEN_BSO);
                        if (outLen > 0 && miGen == generacion && pcmEjecutando) {
                            int written = track.write(outBuf, 0, outLen);
                            if (written < 0) {
                                throw new IOException("AudioTrack.write=" + written);
                            }
                            if (written > 0) {
                                int f = written / (outCh * 2);
                                pcmFramesEscritos += f;
                                framesVuelta += f;
                                ultimoEstado = "BSO: sonando [PCM " + sampleRate + "Hz " + outCh + "ch · " + pistaActual + "]";
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        if (framesVuelta == 0L) {
                            throw new IOException("EOF sin muestras PCM");
                        }
                        framesVuelta = 0L;
                        // Bucle continuo sin recrear AudioTrack
                        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        codec.flush();
                        inputEof = false;
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = codec.getOutputFormat();
                    verificarPcm16(outFmt);
                    int newSr = outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                            ? outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : sampleRate;
                    int newCh = outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                            ? outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : channels;
                    if (newSr >= 8000 && newSr <= 192000 && newCh >= 1 && newCh <= 8) {
                        channels = newCh;
                        int newOutCh = newCh <= 1 ? 1 : 2;
                        if (track == null || newSr != pcmSampleRate || newOutCh != pcmChannels) {
                            synchronized (LOCK) {
                                if (pcmTrackActivo == track) pcmTrackActivo = null;
                            }
                            liberarAudioTrack(track);
                            sampleRate = newSr;
                            outCh = newOutCh;
                            track = crearAudioTrack(sampleRate, channels);
                            synchronized (LOCK) {
                                if (miGen != generacion) {
                                    return;
                                }
                                pcmTrackActivo = track;
                            }
                        }
                    }
                }
            }
        } finally {
            synchronized (LOCK) {
                if (pcmTrackActivo == track) pcmTrackActivo = null;
            }
            liberarAudioTrack(track);
            if (codec != null) {
                try { codec.stop(); } catch (RuntimeException ignored) {}
                try { codec.release(); } catch (RuntimeException ignored) {}
            }
            if (extractor != null) {
                try { extractor.release(); } catch (RuntimeException ignored) {}
            }
            if (fis != null) {
                try { fis.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static void arrancarRespaldoMediaPlayer(final Context app, final List<File> pistas, final String errorPcm, final int miGen) {
        String ultimoError = errorPcm;
        for (File pista : pistas) {
            if (miGen != generacion || !hayPantallaActiva() || !Ajustes.musicaLanzador(app)) {
                return;
            }
            MediaPlayer mp = null;
            FileInputStream fis = null;
            try {
                mp = new MediaPlayer();
                mp.setAudioAttributes(crearAudioAttributes());
                final MediaPlayer refMp = mp;
                mp.setOnCompletionListener(player -> {
                    if (player == mpRespaldo && hayPantallaActiva() && Ajustes.musicaLanzador(app)) {
                        try {
                            player.seekTo(0);
                            player.start();
                        } catch (IllegalStateException ignored) {}
                    }
                });
                mp.setOnErrorListener((player, what, extra) -> {
                    android.util.Log.w("CrowCountry", "BSO MP error " + what + "/" + extra);
                    if (player == refMp && player == mpRespaldo) {
                        ultimoEstado = "BSO: error (MP " + what + "/" + extra + ")";
                        pararInterno(false);
                        if (hayPantallaActiva() && Ajustes.musicaLanzador(app) && reintentos < MAX_REINTENTOS) {
                            reintentos++;
                            UI.removeCallbacks(REINTENTAR_BSO);
                            UI.postDelayed(REINTENTAR_BSO, RETARDO_REINTENTO_MS);
                        }
                    }
                    return true;
                });
                // Mantener FileInputStream abierto durante toda la reproducción
                fis = new FileInputStream(pista);
                mp.setDataSource(fis.getFD());
                mp.prepare();
                mp.setLooping(true);
                mp.setVolume(VOLUMEN_BSO, VOLUMEN_BSO);
                synchronized (LOCK) {
                    if (miGen != generacion || !hayPantallaActiva() || !Ajustes.musicaLanzador(app)) {
                        mp.release();
                        fis.close();
                        return;
                    }
                    cerrarMediaPlayerLocked();
                    mp.start();
                    mpRespaldo = mp;
                    mpFis = fis;
                    pistaActual = pista.getName();
                    pistaBytes = pista.length();
                    motorActivo = "MP";
                    ultimoEstado = "BSO: sonando [MP · " + pistaActual + "]";
                }
                return;
            } catch (IOException | RuntimeException e) {
                ultimoError = (errorPcm != null ? errorPcm + " | " : "") + "MP: " + e.getClass().getSimpleName();
                android.util.Log.w("CrowCountry", "BSO MP respaldo falló (" + pista.getName() + ")", e);
                if (mp != null) {
                    try { mp.release(); } catch (RuntimeException ignored) {}
                }
                if (fis != null) {
                    try { fis.close(); } catch (IOException ignored) {}
                }
            }
        }
        ultimoEstado = "BSO: error (" + (ultimoError != null ? ultimoError : "no reproducible") + ")";
    }
}
