package dev.freetv.launcher;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Panneau de contrôle rapide (touche ROUGE ou tuile PANNEAU RAPIDE) : volet à droite par-dessus
 * l'écran en cours, avec l'état (réseau, stockage, mémoire, température, volume) et des raccourcis
 * personnalisables (Paramètres FREE_TV > PANNEAU RAPIDE). Retour = fermer.
 */
public class QuickActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Ui ui;
    private TextView status;
    private TextView vol;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            updateStatus();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Cfg cfg = new Cfg(this);
        ui = new Ui(this, cfg);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.alpha(0xFF000000, 120));
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        });

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.stroked(ui.bg, ui.fg, 3));
        panel.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(14));
        int w = Math.min(ui.dp(560), getResources().getDisplayMetrics().widthPixels / 2);
        root.addView(panel, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));

        TextView title = ui.text("PANNEAU RAPIDE", 22, ui.bg, true);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        title.setBackgroundColor(ui.fg);
        title.setPadding(ui.dp(12), ui.dp(2), ui.dp(12), ui.dp(4));
        panel.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = ui.text("", 12, ui.fg, false);
        status.setPadding(0, ui.dp(10), 0, ui.dp(8));
        status.setLineSpacing(ui.dp(3), 1f);
        panel.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // volume : toujours présent
        LinearLayout vrow = new LinearLayout(this);
        vrow.setOrientation(LinearLayout.HORIZONTAL);
        vrow.setGravity(Gravity.CENTER_VERTICAL);
        int tw = (w - ui.dp(40)) / 3 - ui.dp(8);
        vrow.addView(tile("VOL -", "voldown", tw));
        vrow.addView(tile("MUET", "mute", tw));
        vrow.addView(tile("VOL +", "volup", tw));
        col.addView(vrow);
        vol = ui.text("", 12, ui.note, true);
        vol.setPadding(ui.dp(4), ui.dp(2), 0, ui.dp(8));
        col.addView(vol);

        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        List<String> ids = cfg.quick();
        for (String id : ids) {
            g.addView(tile(Actions.name(id), id, tw));
        }
        col.addView(g);

        TextView hint = ui.text("RETOUR : FERMER", 10, ui.note, false);
        hint.setPadding(0, ui.dp(6), 0, 0);
        panel.addView(hint);

        setContentView(root);
        if (g.getChildCount() > 0) {
            g.getChildAt(0).requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void updateStatus() {
        String temp = SysInfo.cpuTemp();
        status.setText(new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date())
            + "\nRESEAU    " + SysInfo.netShort(this)
            + "\nSTOCKAGE  " + SysInfo.freeStorage() + " LIBRES"
            + "\nMEMOIRE   " + SysInfo.freeRam(this) + " LIBRES"
            + (temp == null ? "" : "\nTEMP.     " + temp));
        vol.setText("VOLUME " + SysInfo.volume(this));
    }

    private View tile(String label, final String id, int width) {
        final TextView t = ui.text(label, 12, ui.fg, true);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setSingleLine(true);
        t.setBackground(ui.stroked(ui.bg, ui.dim, 2));
        t.setContentDescription(label);
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                t.setBackground(ui.stroked(has ? ui.fg : ui.bg, has ? ui.fg : ui.dim, 2));
                t.setTextColor(has ? ui.bg : ui.fg);
                if (has) {
                    ui.click(t);
                }
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Actions.run(QuickActivity.this, id);
                if (id.startsWith("vol") || id.equals("mute")) {
                    updateStatus();
                } else if (!id.equals("bt")) {
                    finish();
                }
            }
        });
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = width;
        lp.height = ui.dp(56);
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        t.setLayoutParams(lp);
        return t;
    }
}
