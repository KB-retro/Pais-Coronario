package es.kbretro.paiscoronario;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferencias compartidas entre el Lanzador Android y el runtime de Unity. */
final class Ajustes {
    private static final String PREFS = "pais_coronario_prefs";

    static final String K_TOUCH_MODE = "PC_TouchMode";     // 0=Auto, 1=Siempre, 2=Desactivado
    static final String K_TARGET_FPS = "PC_TargetFps";     // 30, 60, 120
    static final String K_ASPECT     = "PC_AspectMode";    // 0=Auto (16:9/4:3), 1=16:9, 2=4:3
    static final String K_CRT_FILTER = "PC_CrtFilter";     // true/false
    static final String K_PSX_DITHER = "PC_PsxDither";     // true/false
    static final String K_DATA_READY = "PC_DataReady";     // true cuando SAF verificó Crow Country_Data
    static final String K_MUSICA     = "PC_MusicaLanzador"; // true/false
    static final String K_SAF_URI    = "PC_SafTreeUri";

    private Ajustes() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int touchMode(Context c) { return prefs(c).getInt(K_TOUCH_MODE, 0); }
    static void setTouchMode(Context c, int v) { prefs(c).edit().putInt(K_TOUCH_MODE, v).apply(); }

    static int targetFps(Context c) { return prefs(c).getInt(K_TARGET_FPS, 60); }
    static void setTargetFps(Context c, int v) { prefs(c).edit().putInt(K_TARGET_FPS, v).apply(); }

    static int aspectMode(Context c) { return prefs(c).getInt(K_ASPECT, 0); }
    static void setAspectMode(Context c, int v) { prefs(c).edit().putInt(K_ASPECT, v).apply(); }

    static boolean crtFilter(Context c) { return prefs(c).getBoolean(K_CRT_FILTER, true); }
    static void setCrtFilter(Context c, boolean v) { prefs(c).edit().putBoolean(K_CRT_FILTER, v).apply(); }

    static boolean psxDither(Context c) { return prefs(c).getBoolean(K_PSX_DITHER, true); }
    static void setPsxDither(Context c, boolean v) { prefs(c).edit().putBoolean(K_PSX_DITHER, v).apply(); }

    static boolean dataReady(Context c) { return prefs(c).getBoolean(K_DATA_READY, false); }
    static void setDataReady(Context c, boolean v) { prefs(c).edit().putBoolean(K_DATA_READY, v).apply(); }

    static boolean musicaLanzador(Context c) { return prefs(c).getBoolean(K_MUSICA, true); }
    static void setMusicaLanzador(Context c, boolean v) { prefs(c).edit().putBoolean(K_MUSICA, v).apply(); }

    static String safUri(Context c) { return prefs(c).getString(K_SAF_URI, ""); }
    static void setSafUri(Context c, String v) { prefs(c).edit().putString(K_SAF_URI, v).apply(); }
}
