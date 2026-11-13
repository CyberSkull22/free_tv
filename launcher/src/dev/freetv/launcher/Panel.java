package dev.freetv.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Base des écrans « liste » (paramètres, réglages Android, infos, HDMI, vie privée, fichiers, APK) :
 * une colonne de lignes à cadre, pilotable au D-pad. OK ou droite = suivant, gauche = précédent.
 * Si un code PIN protège l'écran (needsPin), il est demandé à l'ouverture.
 */
abstract class Panel extends Activity {

    protected Cfg cfg;
    protected Ui ui;
    private LinearLayout list;
    private int focusIdx;
    private int idx;
    private boolean ready;

    protected abstract String title();

    protected abstract void build();

    protected boolean isReady() {
        return ready;
    }

    /** Écran protégé par le code PIN (si un code existe). */
    protected boolean needsPin() {
        return false;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        cfg = new Cfg(this);
        if (needsPin()) {
            Pin.ask(this, cfg, new Runnable() {
                @Override public void run() {
                    ready = true;
                    render();
                }
            }, new Runnable() {
                @Override public void run() {
                    finish();
                }
            });
        } else {
            ready = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ready) {
            render();
        }
    }

    // ------------------------------------------------------------------ écran

    protected void render() {
        ui = new Ui(this, cfg);
        idx = 0;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ui.bg);
        root.setPadding(ui.dp(32), ui.dp(20), ui.dp(32), ui.dp(10));

        TextView t = ui.text(title(), 28, ui.bg, true);
        t.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        t.setBackgroundColor(ui.fg);
        t.setPadding(ui.dp(14), ui.dp(2), ui.dp(14), ui.dp(4));
        root.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, ui.dp(6), 0, ui.dp(30));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        action("< RETOUR", "", new Runnable() {
            @Override public void run() {
                finish();
            }
        });
        try {
            build();
        } catch (RuntimeException e) {
            Diag.log(this, title() + " : " + Diag.stack(e));
            note("ERREUR : " + e);
        }

        View target = list.findViewWithTag(Integer.valueOf(focusIdx));
        if (target == null) {
            target = list.findViewWithTag(Integer.valueOf(0));
        }
        if (target != null) {
            target.requestFocus();
        }
    }

    // ------------------------------------------------------------------ lignes

    protected void section(String name) {
        TextView t = ui.text("> " + name, 13, ui.fg, true);
        t.setLetterSpacing(0.16f);
        t.setPadding(ui.dp(4), ui.dp(16), 0, ui.dp(4));
        list.addView(t);
    }

    protected void note(String s) {
        TextView t = ui.text(s, 11, ui.note, false);
        t.setPadding(ui.dp(4), ui.dp(2), ui.dp(4), ui.dp(2));
        list.addView(t);
    }

    protected void opt(final Cfg.Opt o) {
        row(o.label, "<  " + cfg.val(o) + "  >", new Runnable() {
            @Override public void run() {
                cfg.step(o, 1);
                render();
            }
        }, new Runnable() {
            @Override public void run() {
                cfg.step(o, -1);
                render();
            }
        });
    }

    protected void action(String label, String value, Runnable go) {
        row(label, value, go, null);
    }

    /** Ligne d'information : sélectionnable (pour faire défiler), sans action. */
    protected void info(String label, String value) {
        row(label, value, null, null);
    }

    protected void infos(List<String[]> l) {
        for (String[] kv : l) {
            info(kv[0], kv[1]);
        }
    }

    /** Ligne qui ouvre le premier intent disponible. */
    protected void link(String label, final Intent... intents) {
        boolean ok = false;
        for (Intent i : intents) {
            if (i != null && Ui.resolvable(this, i)) {
                ok = true;
                break;
            }
        }
        row(label, ok ? ">" : "INDISPONIBLE", new Runnable() {
            @Override public void run() {
                Ui.open(Panel.this, intents);
            }
        }, null);
    }

    protected void row(String label, String value, final Runnable next, final Runnable prev) {
        final int my = idx++;
        final LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setFocusableInTouchMode(false);
        r.setClickable(true);
        r.setTag(Integer.valueOf(my));
        r.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
        r.setBackground(ui.frame(false));
        r.setContentDescription(label + " " + value);

        final TextView l = ui.text(label, 15, ui.fg, next != null);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView v = ui.text(value, 15, ui.fg, true);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setMaxWidth(ui.dp(560));
        r.addView(v);

        r.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean has) {
                r.setBackground(ui.frame(has));
                l.setTextColor(has ? ui.bg : ui.fg);
                v.setTextColor(has ? ui.bg : ui.fg);
                if (has) {
                    focusIdx = my;
                    ui.click(r);
                    // valeur longue : on la déroule quand la ligne a le focus
                    v.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                    v.setSelected(true);
                } else {
                    v.setEllipsize(TextUtils.TruncateAt.END);
                    v.setSelected(false);
                }
            }
        });
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                if (next != null) {
                    next.run();
                }
            }
        });
        r.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View view, int code, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN || prev == null) {
                    return false;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    prev.run();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    next.run();
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, ui.dp(3), 0, ui.dp(3));
        list.addView(r, lp);
    }
}
