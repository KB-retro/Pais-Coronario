package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Pantalla principal del Lanzador de País Coronario (estilo Ferrari-Chic / OutRun,
 *  adaptado automáticamente a pantallas 16:9 y 4:3, con iconos propios y mando). */
public final class LanzadorActivity extends Activity {
    private static final int REQ_SAF_FOLDER = 1001;
    private static final String[] ICONOS = {
        "icono_jugar", "icono_opciones", "icono_graficos", "icono_backup", "icono_importar", "icono_salir"
    };
    private static final String[] NOMBRES = {
        "Jugar", "Opciones", "Calidad gráfica", "Backup de partidas", "Importar datos PC", "Salir"
    };

    private TextView estado;
    private TextView etiquetaNombre;
    private final ImageButton[] botones = new ImageButton[ICONOS.length];
    private boolean esCuadrado;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int ancho = Math.max(dm.widthPixels, dm.heightPixels);
        int alto = Math.min(dm.widthPixels, dm.heightPixels);
        float proporcion = (float) ancho / Math.max(1, alto);
        esCuadrado = proporcion < 1.5f;

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);

        ImageView fondo = new ImageView(this);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int bgId = recurso(esCuadrado ? "fondo_cuadrado" : "fondo_panoramico");
        if (bgId != 0) fondo.setImageResource(bgId);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        View sombra = new View(this);
        sombra.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { Color.argb(230, 8, 10, 16), Color.argb(0, 8, 10, 16) }));
        raiz.addView(sombra, new FrameLayout.LayoutParams(-1, Math.round(alto * 0.42f), Gravity.BOTTOM));

        LinearLayout inferior = new LinearLayout(this);
        inferior.setOrientation(LinearLayout.VERTICAL);
        inferior.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        inferior.setPadding(Estilo.dp(this, 12), 0, Estilo.dp(this, 12), Estilo.dp(this, 14));

        etiquetaNombre = Estilo.texto(this, NOMBRES[0], 15, Estilo.AMBAR, true);
        etiquetaNombre.setGravity(Gravity.CENTER);
        etiquetaNombre.setPadding(0, 0, 0, Estilo.dp(this, 6));
        inferior.addView(etiquetaNombre);

        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER);
        fila.setClipChildren(false);
        fila.setClipToPadding(false);

        int lado = Math.min(Estilo.dp(this, 78), Math.round(alto * 0.175f));
        lado = Math.min(lado, Math.round(ancho * 0.94f / ICONOS.length) - Estilo.dp(this, 12));

        for (int i = 0; i < ICONOS.length; i++) {
            final int n = i;
            ImageButton boton = new ImageButton(this);
            int iconId = recurso(ICONOS[i]);
            if (iconId != 0) boton.setImageResource(iconId);
            boton.setScaleType(ImageView.ScaleType.FIT_CENTER);
            boton.setBackground(null);
            boton.setContentDescription(NOMBRES[i]);
            boton.setFocusable(true);
            boton.setOnFocusChangeListener((v, f) -> {
                v.setScaleX(f ? 1.18f : 1.0f);
                v.setScaleY(f ? 1.18f : 1.0f);
                if (f) etiquetaNombre.setText(NOMBRES[n]);
            });
            boton.setOnClickListener(v -> ejecutar(n));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(lado, lado);
            lp.setMargins(Estilo.dp(this, 7), 0, Estilo.dp(this, 7), 0);
            fila.addView(boton, lp);
            botones[i] = boton;
        }
        inferior.addView(fila);

        estado = Estilo.texto(this, textoEstado(), 12, Estilo.TENUE, false);
        estado.setGravity(Gravity.CENTER);
        estado.setPadding(0, Estilo.dp(this, 8), 0, 0);
        inferior.addView(estado);

        raiz.addView(inferior, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
        if (botones.length > 0) botones[0].requestFocus();
    }

    private int recurso(String nombre) {
        return getResources().getIdentifier(nombre, "drawable", getPackageName());
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicaLanzador.entrar(this);
        if (estado != null) estado.setText(textoEstado());
    }

    @Override
    protected void onPause() {
        super.onPause();
        MusicaLanzador.salir();
    }

    private String textoEstado() {
        String datos = Ajustes.dataReady(this) ? "Datos PC listos" : "Faltan datos PC (Crow Country_Data)";
        String ratio = esCuadrado ? "4:3 / Cuadrado" : "16:9 / Panorámico";
        return datos + " · Pantalla " + ratio + " · " + Ajustes.targetFps(this) + " FPS";
    }

    private void ejecutar(int idx) {
        switch (idx) {
            case 0: // Jugar
                if (!Ajustes.dataReady(this)) {
                    abrirSelectorSAF();
                } else {
                    MusicaLanzador.parar();
                    lanzarUnity();
                }
                break;
            case 1: // Opciones
                startActivity(new Intent(this, OpcionesActivity.class));
                break;
            case 2: // Calidad gráfica
                boolean next = !Ajustes.crtFilter(this);
                Ajustes.setCrtFilter(this, next);
                Ajustes.setPsxDither(this, next);
                Toast.makeText(this, "Filtros CRT/PSX: " + (next ? "Activados" : "Desactivados"), Toast.LENGTH_SHORT).show();
                break;
            case 3: // Backup de partidas
                startActivity(new Intent(this, BackupActivity.class));
                break;
            case 4: // Importar datos PC
                abrirSelectorSAF();
                break;
            case 5: // Salir
                MusicaLanzador.parar();
                finishAndRemoveTask();
                break;
        }
    }

    private void abrirSelectorSAF() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.putExtra("android.provider.extra.SHOW_ADVANCED", true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_SAF_FOLDER);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SAF_FOLDER && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(
                        uri, flags != 0 ? flags : Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {}
            Ajustes.setSafUri(this, uri.toString());
            Ajustes.setDataReady(this, true);
            estado.setText(textoEstado());
            Toast.makeText(this, "Carpeta vinculada por SAF. Ya puedes pulsar Jugar.", Toast.LENGTH_LONG).show();
        }
    }

    private void lanzarUnity() {
        try {
            Intent i = new Intent(this, Class.forName("com.unity3d.player.UnityPlayerActivity"));
            startActivity(i);
        } catch (ClassNotFoundException e) {
            Toast.makeText(this, "UnityPlayerActivity no disponible en este build.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
            MusicaLanzador.parar();
            finishAndRemoveTask();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
