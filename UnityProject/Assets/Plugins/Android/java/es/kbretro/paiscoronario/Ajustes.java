package es.kbretro.paiscoronario;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/** Preferencias compartidas entre el Lanzador Android y el proceso :juego de Unity.
 *  Sincroniza además un archivo plano en filesDir para evitar desfases entre procesos. */
final class Ajustes {
    private static final String PREFS = "pais_coronario_prefs";
    static final String PREFS_FILE = "pais_coronario_prefs.properties";

    static final String K_TOUCH_MODE  = "PC_TouchMode";      // 0=Auto, 1=Siempre, 2=Desactivado
    static final String K_TARGET_FPS  = "PC_TargetFps";      // 30, 60, 120
    static final String K_ASPECT      = "PC_AspectMode";     // 0=Auto (16:9/4:3), 1=16:9, 2=4:3
    static final String K_CRT_FILTER  = "PC_CrtFilter";      // true/false
    static final String K_PSX_DITHER  = "PC_PsxDither";      // true/false
    static final String K_DATA_READY  = "PC_DataReady";      // true cuando se verificó Crow Country_Data
    static final String K_MUSICA      = "PC_MusicaLanzador"; // true/false
    static final String K_SAF_URI     = "PC_SafTreeUri";     // URI del .zip o carpeta importada
    static final String K_DATA_SOURCE = "PC_DataSource";     // "", "zip", "dir"
    static final String K_OBB_ID      = "PC_ObbManifestId";  // ID de manifiesto OBB compilado

    private Ajustes() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static File carpetaDatos(Context c) {
        return new File(c.getFilesDir(), "crow_data");
    }

    static File carpetaBso(Context c) {
        return new File(c.getFilesDir(), "bso");
    }

    static File carpetaPersistente(Context c) {
        File ext = c.getExternalFilesDir(null);
        return ext != null ? ext : c.getFilesDir();
    }

    static File carpetaSaves(Context c) {
        return new File(carpetaPersistente(c), "Saves");
    }

    @SuppressWarnings("deprecation")
    static File obbArchivo(Context c) {
        long verCode = 1;
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            verCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception ignored) {}
        File obbDir = c.getObbDir();
        return new File(obbDir, "main." + verCode + "." + c.getPackageName() + ".obb");
    }

    static boolean datosImportados(Context c) {
        return dataReady(c) && new File(carpetaDatos(c), "importado.txt").isFile();
    }

    /** Escribe las preferencias en filesDir/pais_coronario_prefs.properties de forma atómica
     *  para que el proceso :juego de Unity siempre lea los últimos ajustes. */
    static void sincronizarArchivo(Context c) {
        File dir = c.getFilesDir();
        File tmp = new File(dir, PREFS_FILE + ".tmp");
        File dst = new File(dir, PREFS_FILE);
        StringBuilder sb = new StringBuilder(256);
        sb.append(K_TOUCH_MODE).append('=').append(touchMode(c)).append('\n');
        sb.append(K_TARGET_FPS).append('=').append(targetFps(c)).append('\n');
        sb.append(K_ASPECT).append('=').append(aspectMode(c)).append('\n');
        sb.append(K_CRT_FILTER).append('=').append(crtFilter(c)).append('\n');
        sb.append(K_PSX_DITHER).append('=').append(psxDither(c)).append('\n');
        sb.append(K_DATA_READY).append('=').append(dataReady(c)).append('\n');
        sb.append(K_MUSICA).append('=').append(musicaLanzador(c)).append('\n');
        sb.append(K_DATA_SOURCE).append('=').append(sanitizarLinea(dataSource(c))).append('\n');
        sb.append(K_OBB_ID).append('=').append(sanitizarLinea(obbId(c))).append('\n');
        sb.append(K_SAF_URI).append('=').append(sanitizarLinea(safUri(c))).append('\n');
        try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
            w.flush();
        } catch (IOException ignored) {
            return;
        }
        if (!tmp.renameTo(dst)) {
            // Fallback si el sistema de archivos no reemplaza en renameTo
            dst.delete();
            tmp.renameTo(dst);
        }
    }

    private static String sanitizarLinea(String s) {
        if (s == null) return "";
        return s.replace('\r', ' ').replace('\n', ' ');
    }

    static int touchMode(Context c) { return prefs(c).getInt(K_TOUCH_MODE, 0); }
    static void setTouchMode(Context c, int v) { prefs(c).edit().putInt(K_TOUCH_MODE, v).apply(); sincronizarArchivo(c); }

    static int targetFps(Context c) { return prefs(c).getInt(K_TARGET_FPS, 60); }
    static void setTargetFps(Context c, int v) { prefs(c).edit().putInt(K_TARGET_FPS, v).apply(); sincronizarArchivo(c); }

    static int aspectMode(Context c) { return prefs(c).getInt(K_ASPECT, 0); }
    static void setAspectMode(Context c, int v) { prefs(c).edit().putInt(K_ASPECT, v).apply(); sincronizarArchivo(c); }

    static boolean crtFilter(Context c) { return prefs(c).getBoolean(K_CRT_FILTER, true); }
    static void setCrtFilter(Context c, boolean v) { prefs(c).edit().putBoolean(K_CRT_FILTER, v).apply(); sincronizarArchivo(c); }

    static boolean psxDither(Context c) { return prefs(c).getBoolean(K_PSX_DITHER, true); }
    static void setPsxDither(Context c, boolean v) { prefs(c).edit().putBoolean(K_PSX_DITHER, v).apply(); sincronizarArchivo(c); }

    static boolean dataReady(Context c) { return prefs(c).getBoolean(K_DATA_READY, false); }
    static void setDataReady(Context c, boolean v) { prefs(c).edit().putBoolean(K_DATA_READY, v).apply(); sincronizarArchivo(c); }

    static boolean musicaLanzador(Context c) { return prefs(c).getBoolean(K_MUSICA, true); }
    static void setMusicaLanzador(Context c, boolean v) { prefs(c).edit().putBoolean(K_MUSICA, v).apply(); sincronizarArchivo(c); }

    static String safUri(Context c) { return prefs(c).getString(K_SAF_URI, ""); }
    static void setSafUri(Context c, String v) { prefs(c).edit().putString(K_SAF_URI, v == null ? "" : v).apply(); sincronizarArchivo(c); }

    static String dataSource(Context c) { return prefs(c).getString(K_DATA_SOURCE, ""); }
    static void setDataSource(Context c, String v) { prefs(c).edit().putString(K_DATA_SOURCE, v == null ? "" : v).apply(); sincronizarArchivo(c); }

    static String obbId(Context c) { return prefs(c).getString(K_OBB_ID, ""); }
    static void setObbId(Context c, String v) { prefs(c).edit().putString(K_OBB_ID, v == null ? "" : v).apply(); sincronizarArchivo(c); }
}
