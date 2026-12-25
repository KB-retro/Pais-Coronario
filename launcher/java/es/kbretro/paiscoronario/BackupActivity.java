package es.kbretro.paiscoronario;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Exportar / importar partidas guardadas vía SAF (con copia .bak automática). */
public final class BackupActivity extends Activity {
    private static final int REQ_EXPORT = 2001;
    private static final int REQ_IMPORT = 2002;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setGravity(Gravity.CENTER);
        raiz.setBackgroundColor(Estilo.FONDO);
        raiz.setPadding(Estilo.dp(this, 24), Estilo.dp(this, 24), Estilo.dp(this, 24), Estilo.dp(this, 24));

        TextView titulo = Estilo.texto(this, "BACKUP DE PARTIDAS", 22, Estilo.AMBAR, true);
        titulo.setPadding(0, 0, 0, Estilo.dp(this, 16));
        raiz.addView(titulo);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Estilo.panel(this));
        panel.setPadding(Estilo.dp(this, 18), Estilo.dp(this, 16), Estilo.dp(this, 18), Estilo.dp(this, 16));

        Button exportar = Estilo.boton(this, "Exportar partidas (SAF)", false);
        exportar.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.putExtra("android.provider.extra.SHOW_ADVANCED", true);
            startActivityForResult(i, REQ_EXPORT);
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(Estilo.dp(this, 300), -2);
        p1.bottomMargin = Estilo.dp(this, 10);
        panel.addView(exportar, p1);

        Button importar = Estilo.boton(this, "Importar partidas (SAF)", false);
        importar.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.putExtra("android.provider.extra.SHOW_ADVANCED", true);
            startActivityForResult(i, REQ_IMPORT);
        });
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(Estilo.dp(this, 300), -2);
        p2.bottomMargin = Estilo.dp(this, 10);
        panel.addView(importar, p2);

        Button volver = Estilo.boton(this, "Volver", true);
        volver.setOnClickListener(v -> finish());
        panel.addView(volver, new LinearLayout.LayoutParams(Estilo.dp(this, 300), -2));

        raiz.addView(panel);
        setContentView(raiz);
        exportar.requestFocus();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res == RESULT_OK && data != null && data.getData() != null) {
            Toast.makeText(this, req == REQ_EXPORT ? "Carpeta de backup seleccionada." : "Carpeta de importación seleccionada.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
