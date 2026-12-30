package es.kbretro.paiscoronario;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.unity3d.player.UnityPlayer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Catálogo oficial de los 15 logros de Steam de Crow Country (AppID 1996010)
 *  con persistencia compartida entre el proceso :juego y el lanzador (estilo Ferrari-Chic). */
final class Logros {
    static final int ID_BTN_VOLVER = 0x504300B1;

    static final class Logro {
        final String id;
        final String titulo;
        final String descripcion;
        final boolean oculto;

        Logro(String id, String titulo, String descripcion, boolean oculto) {
            this.id = id;
            this.titulo = titulo;
            this.descripcion = descripcion;
            this.oculto = oculto;
        }
    }

    interface Oyente {
        void alDesbloquear(String id);
    }

    static volatile Oyente oyente;
    private static final String ARCHIVO = "logros_crow.properties";

    static final Logro[] TODOS = {
        new Logro("CHECKING_IN", "Hablar con un amigo",
                "Habla con Arthur cuando está esperando en el coche.", false),
        new Logro("SHOTGUN", "Escopeta",
                "Encuentra la escopeta.", false),
        new Logro("MAGNUM", "Revólver Magnum",
                "Encuentra el revólver Magnum.", false),
        new Logro("SECRET_MAP", "Mapa secreto",
                "Encuentra el mapa de secretos.", false),
        new Logro("FLAMETHROWER", "Lanzallamas",
                "Encuentra el lanzallamas.", false),
        new Logro("RUNNING_SHOES", "Zapatillas de correr",
                "Encuentra las zapatillas de correr secretas.", false),
        new Logro("MED_KIT_PRO", "Botiquín Pro",
                "Mejora la potencia de los botiquines.", false),
        new Logro("QUIZMASTER", "Rey del Quiz",
                "Consigue 5 puntos o más en la recreativa Mermaid Quiz.", false),
        new Logro("WISHES_GRANTED", "Deseos cumplidos",
                "Mejora las cuatro armas.", true),
        new Logro("THOROUGH", "Minucioso",
                "Derrota a los cuatro mini-jefes opcionales.", true),
        new Logro("SECRET_HUNTER", "Cazador de secretos",
                "Encuentra los 15 secretos ocultos.", true),
        new Logro("COMPLETE", "Completado",
                "Completa el juego.", false),
        new Logro("B_RANK", "Rango B",
                "Consigue al menos rango B y desbloquea la Palanca.", true),
        new Logro("A_RANK", "Rango A",
                "Consigue al menos rango A y desbloquea el Lanzacuervos.", true),
        new Logro("S_RANK", "Rango S",
                "Consigue rango S y desbloquea las Alas de Cuervo.", true),
    };

    private Logros() {}

    static Logro buscar(String id) {
        if (id == null) return null;
        for (Logro l : TODOS) {
            if (l.id.equalsIgnoreCase(id)) return l;
        }
        return null;
    }

    private static Context contextoApp() {
        try {
            if (UnityPlayer.currentActivity != null) {
                return UnityPlayer.currentActivity.getApplicationContext();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static File archivoLogros(Context c) {
        return new File(c.getFilesDir(), ARCHIVO);
    }

    static synchronized Set<String> desbloqueados(Context c) {
        Set<String> res = new HashSet<>();
        if (c == null) return res;
        File f = archivoLogros(c);
        if (!f.isFile()) return res;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (!t.isEmpty() && !t.startsWith("#")) {
                    res.add(t);
                }
            }
        } catch (IOException ignored) {}
        return res;
    }

    private static synchronized void guardar(Context c, Set<String> set) {
        if (c == null) return;
        File f = archivoLogros(c);
        File tmp = new File(c.getFilesDir(), ARCHIVO + ".tmp");
        StringBuilder sb = new StringBuilder();
        for (String id : set) {
            sb.append(id).append('\n');
        }
        try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
            w.flush();
        } catch (IOException ignored) {
            return;
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            tmp.renameTo(f);
        }
    }

    /** Llamado desde Unity (SteamworksAPI.cs) vía JNI cuando se desbloquea un logro. */
    public static boolean desbloquearDesdeUnity(String id) {
        if (id == null || id.trim().isEmpty()) return false;
        String clean = id.trim();
        Context c = contextoApp();
        if (c == null) return false;
        Set<String> set = desbloqueados(c);
        boolean nuevo = set.add(clean);
        if (nuevo) {
            guardar(c, set);
            Oyente o = oyente;
            if (o != null) o.alDesbloquear(clean);
        }
        return true;
    }

    /** Llamado desde Unity (SteamworksAPI.cs) vía JNI. */
    public static boolean estaDesbloqueado(String id) {
        if (id == null || id.trim().isEmpty()) return false;
        Context c = contextoApp();
        return c != null && desbloqueados(c).contains(id.trim());
    }

    /** Llamado desde Unity (SteamworksAPI.cs) vía JNI. */
    public static boolean limpiarDesdeUnity(String id) {
        if (id == null || id.trim().isEmpty()) return false;
        Context c = contextoApp();
        if (c == null) return false;
        Set<String> set = desbloqueados(c);
        if (set.remove(id.trim())) {
            guardar(c, set);
        }
        return true;
    }

    static LinearLayout construirPanel(Context c, boolean compacto) {
        return construirPanel(c, compacto, null);
    }

    static LinearLayout construirPanel(Context c, boolean compacto, Runnable alVolver) {
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(c));
        int ph = Estilo.dp(c, compacto ? 26 : 28);
        int pv = Estilo.dp(c, compacto ? 24 : 26);
        panel.setPadding(ph, pv, ph, pv);

        Set<String> ok = desbloqueados(c);
        FrameLayout cabecera = new FrameLayout(c);
        TextView titulo = Estilo.texto(c,
                "🏆 " + Idioma.t(c, "Logros") + "  ·  " + ok.size() + " / " + TODOS.length,
                compacto ? 16 : 17, Estilo.AMBAR, true);
        titulo.setGravity(Gravity.CENTER);
        int padSide = Estilo.dp(c, 48);
        titulo.setPadding(padSide, 0, padSide, 0);
        cabecera.addView(titulo, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        if (alVolver != null) {
            View btnVolver = Estilo.botonVolver(c, alVolver);
            btnVolver.setId(ID_BTN_VOLVER);
            btnVolver.setVisibility(Estilo.mostrarVolverTactil(c) ? View.VISIBLE : View.GONE);
            cabecera.addView(btnVolver, new FrameLayout.LayoutParams(
                    Estilo.dp(c, 42), Estilo.dp(c, 34), Gravity.START | Gravity.CENTER_VERTICAL));
        }
        panel.addView(cabecera, new LinearLayout.LayoutParams(-1, -2));

        Estilo.SmoothScrollView scroll = new Estilo.SmoothScrollView(c);
        scroll.setFocusable(false);
        LinearLayout lista = new LinearLayout(c);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setClipChildren(false);
        lista.setClipToPadding(false);
        int lpPad = Estilo.dp(c, 4);
        lista.setPadding(lpPad, lpPad, lpPad, lpPad);
        scroll.addView(lista);

        for (Logro l : TODOS) {
            boolean desbl = ok.contains(l.id);
            LinearLayout fila = new LinearLayout(c);
            fila.setOrientation(LinearLayout.HORIZONTAL);
            fila.setGravity(Gravity.CENTER_VERTICAL);
            int fp = Estilo.dp(c, 10);
            fila.setPadding(fp, fp, fp, fp);
            fila.setBackground(Estilo.fondo(c,
                    desbl ? Color.argb(175, 42, 62, 54) : Color.argb(135, 34, 40, 56), 10));
            Estilo.foco(fila, 10, () -> scroll.centrarSuave(fila));

            TextView badge = Estilo.texto(c, desbl ? "🏆" : "🔒", 18,
                    desbl ? Estilo.AMBAR : Estilo.TENUE, true);
            badge.setPadding(0, 0, Estilo.dp(c, 10), 0);
            fila.addView(badge);

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(Estilo.texto(c, l.titulo, 14,
                    desbl ? Estilo.TEXTO : Estilo.TENUE, true));
            String desc = (!desbl && l.oculto) ? Idioma.t(c, "Logro oculto. Sigue explorando Crow Country.") : l.descripcion;
            col.addView(Estilo.texto(c, desc, 12,
                    desbl ? Estilo.CIAN : Estilo.TENUE, false));
            fila.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView estado = Estilo.texto(c, Idioma.t(c, desbl ? "DESBLOQUEADO" : "BLOQUEADO"),
                    11, desbl ? Estilo.AMBAR : Estilo.TENUE, true);
            fila.addView(estado);

            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
            flp.bottomMargin = Estilo.dp(c, 6);
            lista.addView(fila, flp);
        }

        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        slp.topMargin = Estilo.dp(c, 8);
        panel.addView(scroll, slp);

        TextView ayuda = Estilo.texto(c, Idioma.t(c, "▲ / ▼ desplazarse  ·  Ⓑ volver"), 11, Estilo.TENUE, false);
        ayuda.setGravity(Gravity.CENTER);
        ayuda.setPadding(0, Estilo.dp(c, 6), 0, 0);
        panel.addView(ayuda);

        panel.setTag(lista);
        return panel;
    }

    static Dialog mostrarDialogo(Context c, Runnable alCerrar) {
        final Dialog[] ref = new Dialog[1];
        LinearLayout panel = construirPanel(c, true, () -> {
            if (ref[0] != null) ref[0].dismiss();
        });
        Dialog dlg = new Dialog(c);
        ref[0] = dlg;
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(panel);
        dlg.setOnDismissListener(d -> {
            if (alCerrar != null) alCerrar.run();
        });
        dlg.setOnKeyListener((d, kc, ev) -> {
            if ((kc == KeyEvent.KEYCODE_BUTTON_B || kc == KeyEvent.KEYCODE_BACK)
                    && ev.getAction() == KeyEvent.ACTION_UP) {
                dlg.dismiss();
                return true;
            }
            return false;
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.65f);
        }
        dlg.show();
        if (w != null) {
            int[] sz = Estilo.tamanoPanel(c, true);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = sz[0];
            lp.height = sz[1];
            w.setAttributes(lp);
        }
        Object tag = panel.getTag();
        if (tag instanceof LinearLayout && ((LinearLayout) tag).getChildCount() > 0) {
            ((LinearLayout) tag).getChildAt(0).requestFocus();
        }
        return dlg;
    }
}
