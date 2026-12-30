package es.kbretro.paiscoronario;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/** Preferencias compartidas entre el Lanzador Android y el proceso :juego de Unity.
 *  Sincroniza además un archivo plano en filesDir para evitar desfases entre procesos. */
final class Ajustes {
    private static final String PREFS = "pais_coronario_prefs";
    static final String PREFS_FILE = "pais_coronario_prefs.properties";
    private static final Object FILE_LOCK = new Object();

    static final String K_TOUCH_MODE    = "PC_TouchMode";       // 0=Auto, 1=Siempre, 2=Desactivado
    static final String K_TOUCH_LAYOUT_169 = "PC_TouchLayout169"; // id=x,y;...
    static final String K_TOUCH_LAYOUT_43  = "PC_TouchLayout43";  // id=x,y;...
    static final String K_TOUCH_SCALE      = "PC_TouchScale";     // 75..130 (%)
    static final String K_TOUCH_STYLE      = "PC_TouchStyle";     // 0=Crow Country, 1=Xbox
    static final String K_TOUCH_MAP        = "PC_TouchMap";       // slot=action;...
    static final String K_TOUCH_XBOX_169   = "PC_TouchXbox169";   // id=x,y;...
    static final String K_TOUCH_XBOX_43    = "PC_TouchXbox43";    // id=x,y;...
    static final String K_TOUCH_XBOX_MAP   = "PC_TouchXboxMap";   // slot=action;...
    static final String K_TARGET_FPS    = "PC_TargetFps";       // 30, 60, 120
    static final String K_ASPECT        = "PC_AspectMode";      // 0=Auto (16:9/4:3), 1=16:9, 2=4:3
    static final String K_CRT_FILTER    = "PC_CrtFilter";       // true/false
    static final String K_PSX_DITHER    = "PC_PsxDither";       // true/false
    static final String K_NATIVE_FILTER = "PC_NativeFilter";    // true/false (CrowCountryCamEffect original)
    static final String K_PAD_LAYOUT    = "PC_PadLayout";       // 0=Auto, 1=Xbox, 2=Nintendo, 3=PlayStation
    static final String K_VIBRATE       = "PC_Vibrate";         // true/false (mandos y motor interno)
    static final String K_UPSCALER      = "PC_Upscaler";        // 0=Off, 1=FXAA, 2=CAS, 3=FSR1, 4=FXAA+FSR1
    static final String K_RES_SCALE     = "PC_ResScale";        // 0=0.5x, 1=0.75x, 2=1.0x, 3=1.25x, 4=1.5x
    static final String K_SHARPNESS     = "PC_Sharpness";       // 0..3
    static final String K_VISUAL_FILTER = "PC_VisualFilter";    // 0..8
    static final String K_CHEAT_GOD     = "PC_Cheat_GodMode";   // true/false
    static final String K_CHEAT_AMMO    = "PC_Cheat_InfiniteAmmo"; // true/false
    static final String K_CHEAT_TIMER   = "PC_Cheat_FreezeTimer";  // true/false
    static final String K_CHEAT_BRIGHT  = "PC_Cheat_FullBright";   // true/false
    static final String K_CHEAT_UNLOCK  = "PC_Cheat_UnlockAll";    // true/false
    static final String K_CHEAT_SPEED   = "PC_Cheat_Speed";        // 0..5 (2=1.0x)
    static final String K_DATA_READY    = "PC_DataReady";       // true cuando se verificó Crow Country_Data
    static final String K_FPS_COUNTER   = "PC_FpsCounter";      // true/false
    static final String K_MUSICA        = "PC_MusicaLanzador";  // true/false
    static final String K_SAF_URI       = "PC_SafTreeUri";      // URI del .zip o carpeta importada
    static final String K_DATA_SOURCE   = "PC_DataSource";      // "", "zip", "dir"
    static final String K_OBB_ID        = "PC_ObbManifestId";   // ID de manifiesto OBB compilado
    static final String K_INTRO_VISTA   = "PC_IntroVista";      // true tras ver la intro una vez
    static final String K_LANGUAGE      = "PC_Language";        // 0=Auto, 1..10=I2 index + 1
    static final String K_LANGUAGE_RESOLVED = "PC_LanguageResolved"; // 0..9 índice I2 resuelto para Unity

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

    static String leerManifestIdApk(Context c) {
        try (java.io.InputStream in = c.getAssets().open("cc/manifest.tsv");
             java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            for (int i = 0; i < 16 && (line = r.readLine()) != null; i++) {
                if (line.startsWith("V\t")) {
                    return line.substring(2).trim();
                }
            }
        } catch (IOException ignored) {}
        return "";
    }

    @SuppressWarnings("deprecation")
    static File obbArchivo(Context c) {
        long verCode = 1;
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            verCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception ignored) {}
        File obbDir = c.getObbDir();
        String pkg = c.getPackageName();
        File expected = new File(obbDir, "main." + verCode + "." + pkg + ".obb");
        if (!expected.isFile() || expected.length() <= 1024L) {
            // Al actualizar la APK cambia versionCode: migrar el OBB anterior solo si el ID de manifiesto coincide.
            String apkId = leerManifestIdApk(c);
            String savedId = obbId(c);
            boolean compatible = apkId.isEmpty() || apkId.equals(savedId);
            if (compatible && obbDir != null && obbDir.isDirectory()) {
                File[] files = obbDir.listFiles();
                if (files != null) {
                    String prefix = "main.";
                    String suffix = "." + pkg + ".obb";
                    for (File f : files) {
                        String n = f.getName();
                        if (f.isFile() && f.length() > 1024L && n.startsWith(prefix) && n.endsWith(suffix) && !f.equals(expected)) {
                            if (f.renameTo(expected)) {
                                break;
                            }
                        }
                    }
                }
            }
        }
        return expected;
    }

    static boolean datosImportados(Context c) {
        return dataReady(c) && new File(carpetaDatos(c), "importado.txt").isFile();
    }

    /** Recarga las preferencias desde filesDir/pais_coronario_prefs.properties al cache local
     *  de SharedPreferences para mantener sincronizados el proceso principal y :juego. */
    static void recargarDesdeArchivo(Context c) {
        if (c == null) return;
        synchronized (FILE_LOCK) {
            File src = new File(c.getFilesDir(), PREFS_FILE);
            if (!src.isFile()) return;
            SharedPreferences.Editor ed = prefs(c).edit();
            boolean changed = false;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(src), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String k = line.substring(0, eq);
                    String v = line.substring(eq + 1);
                    switch (k) {
                        case K_TOUCH_MODE:
                        case K_TOUCH_SCALE:
                        case K_TOUCH_STYLE:
                        case K_TARGET_FPS:
                        case K_ASPECT:
                        case K_PAD_LAYOUT:
                        case K_UPSCALER:
                        case K_RES_SCALE:
                        case K_SHARPNESS:
                        case K_VISUAL_FILTER:
                        case K_CHEAT_SPEED:
                        case K_LANGUAGE:
                            try {
                                ed.putInt(k, Integer.parseInt(v.trim()));
                                changed = true;
                            } catch (NumberFormatException ignored) {}
                            break;
                        case K_CRT_FILTER:
                        case K_PSX_DITHER:
                        case K_NATIVE_FILTER:
                        case K_VIBRATE:
                        case K_CHEAT_GOD:
                        case K_CHEAT_AMMO:
                        case K_CHEAT_TIMER:
                        case K_CHEAT_BRIGHT:
                        case K_CHEAT_UNLOCK:
                        case K_DATA_READY:
                        case K_FPS_COUNTER:
                        case K_MUSICA:
                            ed.putBoolean(k, "true".equalsIgnoreCase(v.trim()));
                            changed = true;
                            break;
                        case K_TOUCH_LAYOUT_169:
                        case K_TOUCH_LAYOUT_43:
                        case K_TOUCH_MAP:
                        case K_TOUCH_XBOX_169:
                        case K_TOUCH_XBOX_43:
                        case K_TOUCH_XBOX_MAP:
                        case K_DATA_SOURCE:
                        case K_OBB_ID:
                        case K_SAF_URI:
                            ed.putString(k, v);
                            changed = true;
                            break;
                        default:
                            break;
                    }
                }
            } catch (IOException ignored) {
                return;
            }
            if (changed) {
                ed.apply();
            }
        }
    }

    /** Escribe las preferencias en filesDir/pais_coronario_prefs.properties de forma atómica
     *  para que el proceso :juego de Unity siempre lea los últimos ajustes. */
    static void sincronizarArchivo(Context c) {
        if (c == null) return;
        synchronized (FILE_LOCK) {
            File dir = c.getFilesDir();
            File tmp = new File(dir, PREFS_FILE + "." + android.os.Process.myPid() + "." + Thread.currentThread().getId() + ".tmp");
            File dst = new File(dir, PREFS_FILE);
            StringBuilder sb = new StringBuilder(640);
            sb.append(K_TOUCH_MODE).append('=').append(touchMode(c)).append('\n');
            sb.append(K_TOUCH_LAYOUT_169).append('=').append(sanitizarLinea(touchLayout169(c))).append('\n');
            sb.append(K_TOUCH_LAYOUT_43).append('=').append(sanitizarLinea(touchLayout43(c))).append('\n');
            sb.append(K_TOUCH_SCALE).append('=').append(touchScale(c)).append('\n');
            sb.append(K_TOUCH_STYLE).append('=').append(touchStyle(c)).append('\n');
            sb.append(K_TOUCH_MAP).append('=').append(sanitizarLinea(touchMap(c))).append('\n');
            sb.append(K_TOUCH_XBOX_169).append('=').append(sanitizarLinea(touchXbox169(c))).append('\n');
            sb.append(K_TOUCH_XBOX_43).append('=').append(sanitizarLinea(touchXbox43(c))).append('\n');
            sb.append(K_TOUCH_XBOX_MAP).append('=').append(sanitizarLinea(touchXboxMap(c))).append('\n');
            sb.append(K_TARGET_FPS).append('=').append(targetFps(c)).append('\n');
            sb.append(K_ASPECT).append('=').append(aspectMode(c)).append('\n');
            sb.append(K_CRT_FILTER).append('=').append(crtFilter(c)).append('\n');
            sb.append(K_PSX_DITHER).append('=').append(psxDither(c)).append('\n');
            sb.append(K_NATIVE_FILTER).append('=').append(nativeFilter(c)).append('\n');
            sb.append(K_PAD_LAYOUT).append('=').append(padLayout(c)).append('\n');
            sb.append(K_VIBRATE).append('=').append(vibracion(c)).append('\n');
            sb.append(K_UPSCALER).append('=').append(upscaler(c)).append('\n');
            sb.append(K_RES_SCALE).append('=').append(resScale(c)).append('\n');
            sb.append(K_SHARPNESS).append('=').append(sharpness(c)).append('\n');
            sb.append(K_VISUAL_FILTER).append('=').append(visualFilter(c)).append('\n');
            sb.append(K_CHEAT_GOD).append('=').append(cheatGod(c)).append('\n');
            sb.append(K_CHEAT_AMMO).append('=').append(cheatAmmo(c)).append('\n');
            sb.append(K_CHEAT_TIMER).append('=').append(cheatTimer(c)).append('\n');
            sb.append(K_CHEAT_BRIGHT).append('=').append(cheatBright(c)).append('\n');
            sb.append(K_CHEAT_UNLOCK).append('=').append(cheatUnlock(c)).append('\n');
            sb.append(K_CHEAT_SPEED).append('=').append(cheatSpeed(c)).append('\n');
            sb.append(K_DATA_READY).append('=').append(dataReady(c)).append('\n');
            sb.append(K_FPS_COUNTER).append('=').append(fpsCounter(c)).append('\n');
            sb.append(K_MUSICA).append('=').append(musicaLanzador(c)).append('\n');
            sb.append(K_DATA_SOURCE).append('=').append(sanitizarLinea(dataSource(c))).append('\n');
            sb.append(K_OBB_ID).append('=').append(sanitizarLinea(obbId(c))).append('\n');
            sb.append(K_SAF_URI).append('=').append(sanitizarLinea(safUri(c))).append('\n');
            sb.append(K_LANGUAGE).append('=').append(language(c)).append('\n');
            sb.append(K_LANGUAGE_RESOLVED).append('=').append(Idioma.resolverIndiceI2(c)).append('\n');
            try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                w.write(sb.toString());
                w.flush();
            } catch (IOException ignored) {
                tmp.delete();
                return;
            }
            if (!tmp.renameTo(dst)) {
                // Fallback si el sistema de archivos no reemplaza en renameTo
                dst.delete();
                if (!tmp.renameTo(dst)) {
                    tmp.delete();
                }
            }
        }
    }

    private static void putInt(Context c, String k, int v) {
        synchronized (FILE_LOCK) {
            recargarDesdeArchivo(c);
            prefs(c).edit().putInt(k, v).apply();
            sincronizarArchivo(c);
        }
    }

    private static void putBool(Context c, String k, boolean v) {
        synchronized (FILE_LOCK) {
            recargarDesdeArchivo(c);
            prefs(c).edit().putBoolean(k, v).apply();
            sincronizarArchivo(c);
        }
    }

    private static void putStr(Context c, String k, String v) {
        synchronized (FILE_LOCK) {
            recargarDesdeArchivo(c);
            prefs(c).edit().putString(k, v == null ? "" : v).apply();
            sincronizarArchivo(c);
        }
    }

    private static String sanitizarLinea(String s) {
        if (s == null) return "";
        return s.replace('\r', ' ').replace('\n', ' ');
    }

    static int touchMode(Context c) { return prefs(c).getInt(K_TOUCH_MODE, 0); }
    static void setTouchMode(Context c, int v) { putInt(c, K_TOUCH_MODE, v); }

    static String touchLayout169(Context c) { return prefs(c).getString(K_TOUCH_LAYOUT_169, ""); }
    static void setTouchLayout169(Context c, String v) { putStr(c, K_TOUCH_LAYOUT_169, v); }

    static String touchLayout43(Context c) { return prefs(c).getString(K_TOUCH_LAYOUT_43, ""); }
    static void setTouchLayout43(Context c, String v) { putStr(c, K_TOUCH_LAYOUT_43, v); }

    static int touchScale(Context c) { return Math.max(75, Math.min(130, prefs(c).getInt(K_TOUCH_SCALE, 100))); }
    static void setTouchScale(Context c, int v) { putInt(c, K_TOUCH_SCALE, Math.max(75, Math.min(130, v))); }

    static int touchStyle(Context c) { return Math.max(0, Math.min(1, prefs(c).getInt(K_TOUCH_STYLE, 0))); }
    static void setTouchStyle(Context c, int v) { putInt(c, K_TOUCH_STYLE, Math.max(0, Math.min(1, v))); }

    static String touchMap(Context c) { return prefs(c).getString(K_TOUCH_MAP, ""); }
    static void setTouchMap(Context c, String v) { putStr(c, K_TOUCH_MAP, v); }

    static String touchXbox169(Context c) { return prefs(c).getString(K_TOUCH_XBOX_169, ""); }
    static void setTouchXbox169(Context c, String v) { putStr(c, K_TOUCH_XBOX_169, v); }

    static String touchXbox43(Context c) { return prefs(c).getString(K_TOUCH_XBOX_43, ""); }
    static void setTouchXbox43(Context c, String v) { putStr(c, K_TOUCH_XBOX_43, v); }

    static String touchXboxMap(Context c) { return prefs(c).getString(K_TOUCH_XBOX_MAP, ""); }
    static void setTouchXboxMap(Context c, String v) { putStr(c, K_TOUCH_XBOX_MAP, v); }

    static int targetFps(Context c) { return prefs(c).getInt(K_TARGET_FPS, 60); }
    static void setTargetFps(Context c, int v) { putInt(c, K_TARGET_FPS, v); }

    static int aspectMode(Context c) { return prefs(c).getInt(K_ASPECT, 0); }
    static void setAspectMode(Context c, int v) { putInt(c, K_ASPECT, v); }

    static boolean crtFilter(Context c) { return prefs(c).getBoolean(K_CRT_FILTER, true); }
    static void setCrtFilter(Context c, boolean v) { putBool(c, K_CRT_FILTER, v); }

    static boolean psxDither(Context c) { return prefs(c).getBoolean(K_PSX_DITHER, true); }
    static void setPsxDither(Context c, boolean v) { putBool(c, K_PSX_DITHER, v); }

    static boolean nativeFilter(Context c) { return prefs(c).getBoolean(K_NATIVE_FILTER, true); }
    static void setNativeFilter(Context c, boolean v) { putBool(c, K_NATIVE_FILTER, v); }

    static int padLayout(Context c) { return prefs(c).getInt(K_PAD_LAYOUT, 0); }
    static void setPadLayout(Context c, int v) { putInt(c, K_PAD_LAYOUT, v); }

    static boolean vibracion(Context c) { return prefs(c).getBoolean(K_VIBRATE, true); }
    static void setVibracion(Context c, boolean v) { putBool(c, K_VIBRATE, v); }

    static int upscaler(Context c) { return prefs(c).getInt(K_UPSCALER, 0); }
    static void setUpscaler(Context c, int v) { putInt(c, K_UPSCALER, v); }

    static int resScale(Context c) { return prefs(c).getInt(K_RES_SCALE, 2); }
    static void setResScale(Context c, int v) { putInt(c, K_RES_SCALE, v); }

    static int sharpness(Context c) { return prefs(c).getInt(K_SHARPNESS, 1); }
    static void setSharpness(Context c, int v) { putInt(c, K_SHARPNESS, v); }

    static int visualFilter(Context c) { return prefs(c).getInt(K_VISUAL_FILTER, 0); }
    static void setVisualFilter(Context c, int v) { putInt(c, K_VISUAL_FILTER, v); }

    static boolean cheatGod(Context c) { return prefs(c).getBoolean(K_CHEAT_GOD, false); }
    static void setCheatGod(Context c, boolean v) { putBool(c, K_CHEAT_GOD, v); }

    static boolean cheatAmmo(Context c) { return prefs(c).getBoolean(K_CHEAT_AMMO, false); }
    static void setCheatAmmo(Context c, boolean v) { putBool(c, K_CHEAT_AMMO, v); }

    static boolean cheatTimer(Context c) { return prefs(c).getBoolean(K_CHEAT_TIMER, false); }
    static void setCheatTimer(Context c, boolean v) { putBool(c, K_CHEAT_TIMER, v); }

    static boolean cheatBright(Context c) { return prefs(c).getBoolean(K_CHEAT_BRIGHT, false); }
    static void setCheatBright(Context c, boolean v) { putBool(c, K_CHEAT_BRIGHT, v); }

    static boolean cheatUnlock(Context c) { return prefs(c).getBoolean(K_CHEAT_UNLOCK, false); }
    static void setCheatUnlock(Context c, boolean v) { putBool(c, K_CHEAT_UNLOCK, v); }

    static int cheatSpeed(Context c) { return prefs(c).getInt(K_CHEAT_SPEED, 2); }
    static void setCheatSpeed(Context c, int v) { putInt(c, K_CHEAT_SPEED, v); }

    static boolean dataReady(Context c) { return prefs(c).getBoolean(K_DATA_READY, false); }
    static void setDataReady(Context c, boolean v) { putBool(c, K_DATA_READY, v); }

    static boolean fpsCounter(Context c) { return prefs(c).getBoolean(K_FPS_COUNTER, false); }
    static void setFpsCounter(Context c, boolean v) { putBool(c, K_FPS_COUNTER, v); }

    static boolean musicaLanzador(Context c) { return prefs(c).getBoolean(K_MUSICA, true); }
    static void setMusicaLanzador(Context c, boolean v) { putBool(c, K_MUSICA, v); }

    static String safUri(Context c) { return prefs(c).getString(K_SAF_URI, ""); }
    static void setSafUri(Context c, String v) { putStr(c, K_SAF_URI, v); }

    static String dataSource(Context c) { return prefs(c).getString(K_DATA_SOURCE, ""); }
    static void setDataSource(Context c, String v) { putStr(c, K_DATA_SOURCE, v); }

    static String obbId(Context c) { return prefs(c).getString(K_OBB_ID, ""); }
    static void setObbId(Context c, String v) { putStr(c, K_OBB_ID, v); }

    static boolean introVista(Context c) { return prefs(c).getBoolean(K_INTRO_VISTA, false); }
    static void setIntroVista(Context c, boolean v) { prefs(c).edit().putBoolean(K_INTRO_VISTA, v).apply(); }

    static int language(Context c) { return Math.max(0, Math.min(10, prefs(c).getInt(K_LANGUAGE, 0))); }
    static void setLanguage(Context c, int v) {
        putInt(c, K_LANGUAGE, Math.max(0, Math.min(10, v)));
    }
}
