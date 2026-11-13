package dev.freetv.launcher;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Style commun à tous les écrans : couleurs du thème (toujours noir et blanc), textes monospace,
 * cadres francs. Les tailles de texte suivent le réglage TAILLE DU TEXTE.
 */
final class Ui {

    final Context c;
    final Cfg cfg;
    final int fg;
    final int bg;
    /** Bordures des éléments sans focus. */
    final int dim;
    /** Texte secondaire (notes). */
    final int note;
    final boolean light;
    /** Multiplicateur d'épaisseur des bordures (contraste élevé = 2). */
    final int stroke;
    final float font;

    Ui(Context c, Cfg cfg) {
        this.c = c;
        this.cfg = cfg;
        int t = cfg.get(Cfg.THEME);
        light = t == 1;
        switch (t) {
            case 1:
                fg = 0xFF000000; bg = 0xFFFFFFFF; dim = 0xFFB5B5B5; note = 0xFF6E6E6E;
                break;
            case 2:
                fg = 0xFFFFFFFF; bg = 0xFF000000; dim = 0xFFFFFFFF; note = 0xFFE6E6E6;
                break;
            case 3:
                fg = 0xFFBDBDBD; bg = 0xFF000000; dim = 0xFF262626; note = 0xFF767676;
                break;
            default:
                fg = 0xFFFFFFFF; bg = 0xFF000000; dim = 0xFF3A3A3A; note = 0xFF8C8C8C;
                break;
        }
        stroke = t == 2 ? 2 : 1;
        font = cfg.fontScale();
    }

    int dp(float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * font);
        t.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setIncludeFontPadding(false);
        return t;
    }

    Drawable stroked(int fill, int strokeColor, int widthDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(widthDp * stroke), strokeColor);
        return d;
    }

    /** Cadre d'une ligne de liste (plein quand elle a le focus). */
    Drawable frame(boolean focused) {
        return stroked(focused ? fg : bg, focused ? fg : dim, 2);
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Niveaux de gris contrastés ; inversés quand l'icône est sur fond blanc. */
    static ColorMatrixColorFilter mono(boolean invert) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0f);
        float k = invert ? -1.35f : 1.35f;
        float o = invert ? 295f : -40f;
        m.postConcat(new ColorMatrix(new float[] {
            k, 0, 0, 0, o,
            0, k, 0, 0, o,
            0, 0, k, 0, o,
            0, 0, 0, 1, 0,
        }));
        return new ColorMatrixColorFilter(m);
    }

    /** Petit clic de navigation si SONS = OUI. */
    void click(View v) {
        if (cfg.sounds()) {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.playSoundEffect(AudioManager.FX_FOCUS_NAVIGATION_DOWN, 0.4f);
            }
        }
    }

    // ------------------------------------------------------------------ intents

    static boolean resolvable(Context c, Intent i) {
        try {
            return i.resolveActivity(c.getPackageManager()) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Ouvre le premier intent qui existe sur cette TV ; message sinon. */
    static boolean open(Context c, Intent... intents) {
        for (Intent i : intents) {
            if (i == null) {
                continue;
            }
            if (!(c instanceof android.app.Activity)) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            try {
                if (resolvable(c, i)) {
                    c.startActivity(i);
                    return true;
                }
            } catch (ActivityNotFoundException | SecurityException e) {
                Diag.log(c, "OUVERTURE IMPOSSIBLE " + i + " : " + e);
            }
        }
        toast(c, "INDISPONIBLE SUR CETTE TV");
        return false;
    }

    static Intent action(String a) {
        return new Intent(a);
    }

    /** Intent de lancement d'un paquet (écran TV d'abord). */
    static Intent launchOf(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        Intent i = null;
        try {
            i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) {
                i = pm.getLaunchIntentForPackage(pkg);
            }
        } catch (RuntimeException ignored) {
            // paquet absent
        }
        return i;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }
}
