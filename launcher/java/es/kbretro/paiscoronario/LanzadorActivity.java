package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Pantalla principal del Lanzador de País Coronario (estilo Ferrari-Chic / OutRun,
 *  adaptado automáticamente a pantallas 16:9 y 4:3, con soporte táctil y de mando). */
public final class LanzadorActivity extends Activity {
    private static final int REQ_SAF_FOLDER = 1001;
    private static final String[] NOMBRES = {
        "Jugar", "Opciones", "Calidad gráfica", "Backup de partidas", "Importar datos PC", "Salir"
    };

    private TextView estado;
    private Button[] botones;
    private boolean esCuadrado;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        Rect r = getWindowManager().getMaximumWindowMetrics().getBounds();
        float proporcion = (float) Math.max(r.width(), r.height()) / Math.max(1, Math.min(r.width(), r.height()));
        esCuadrado = proporcion < 1.5f;

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Estilo.FONDO);

        LinearLayout centro = new LinearLayout(this);
        centro.setOrientation(LinearLayout.VERTICAL);
        centro.setGravity(Gravity.CENTER);
        centro.setPadding(Estilo.dp(this, 24), Estilo.dp(this, 20), Estilo.dp(this, 24), Estilo.dp(this, 20));

        TextView titulo = Estilo.texto(this, "PAÍS CORONARIO", esCuadrado ? 24 : 28, Estilo.AMBAR, true);
        titulo.setGravity(Gravity.CENTER);
        centro.addView(titulo);

        TextView subtitulo = Estilo.texto(this, "Port Android (16:9 / 4:3 nativo · OBB + SAF)", 13, Estilo.TENUE, false);
        subtitulo.setGravity(Gravity.CENTER);
        subtitulo.setPadding(0, Estilo.dp(this, 4), 0, Estilo.dp(this, 16));
        centro.addView(subtitulo);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(this));
        panel.setPadding(Estilo.dp(this, 18), Estilo.dp(this, 16), Estilo.dp(this, 18), Estilo.dp(this, 16));

        botones = new Button[NOMBRES.length];
        for (int i = 0; i < NOMBRES.length; i++) {
            final int idx = i;
            Button btn = Estilo.boton(this, NOMBRES[i], i == 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                esCuadrado ? Estilo.dp(this, 280) : Estilo.dp(this, 340),
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (i < NOMBRES.length - 1) ? Estilo.dp(this, 8) : 0;
            btn.setOnClickListener(v -> ejecutar(idx));
            panel.addView(btn, lp);
            botones[i] = btn;
        }
        centro.addView(panel);

        estado = Estilo.texto(this, textoEstado(), 12, Estilo.TENUE, false);
        estado.setGravity(Gravity.CENTER);
        estado.setPadding(0, Estilo.dp(this, 12), 0, 0);
        centro.addView(estado);

        raiz.addView(centro, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
        if (botones.length > 0) botones[0].requestFocus();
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
                    lanzarUnity();
                }
                break;
            case 1: // Opciones
                startActivity(new Intent(this, OpcionesActivity.class));
                break;
            case 2: // Calidad gráfica
                alternarGraficos();
                break;
            case 3: // Backup de partidas
                startActivity(new Intent(this, BackupActivity.class));
                break;
            case 4: // Importar datos PC
                abrirSelectorSAF();
                break;
            case 5: // Salir
                finishAndRemoveTask();
                break;
        }
    }

    private void alternarGraficos() {
        boolean next = !Ajustes.crtFilter(this);
        Ajustes.setCrtFilter(this, next);
        Ajustes.setPsxDither(this, next);
        Toast.makeText(this, "Filtros CRT/PSX: " + (next ? "Activados" : "Desactivados"), Toast.LENGTH_SHORT).show();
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
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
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
            finishAndRemoveTask();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
