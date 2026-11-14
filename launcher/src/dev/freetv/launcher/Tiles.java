package dev.freetv.launcher;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Tuiles de l'accueil CLASSIQUE : favoris en grand (cadre épais + ombre dure) et tuiles des listes
 * (cadre fin). Le focus inverse les couleurs et grossit la tuile ; le reste (infos, lancement)
 * est laissé à l'appelant via Focus.
 */
final class Tiles {

    /** Appelé à chaque prise / perte de focus d'une tuile. */
    interface Focus {
        void changed(View tile, boolean has);
    }

    private final Context c;
    private final Ui ui;
    private final Cfg cfg;

    Tiles(Context c, Ui ui, Cfg cfg) {
        this.c = c;
        this.ui = ui;
        this.cfg = cfg;
    }

    /** Favori en grand : cadre épais, ombre dure décalée, icône en haut, nom (label) en bas. */
    View big(App a, String label, int width, final Focus focus) {
        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setClickable(true);
        box.setTag(a.pkg);
        box.setPadding(ui.dp(12), ui.dp(8), ui.dp(17), ui.dp(13));
        box.setBackground(shadowFrame(false));

        final ImageView img;
        TextView glyph = null;
        if (a.art != null) {
            img = new ImageView(c);
            img.setImageDrawable(a.art);
            img.setScaleType(ImageView.ScaleType.FIT_START);
            img.setColorFilter(Ui.mono(ui.light));
            box.addView(img, new LinearLayout.LayoutParams(a.banner ? ui.dp(96) : ui.dp(34), ui.dp(34)));
        } else {
            img = null;
            glyph = ui.text("[?]", 24, ui.fg, true);
            box.addView(glyph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(34)));
        }
        View spacer = new View(c);
        box.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        final TextView name = ui.text(label.toUpperCase(Locale.ROOT), 15, ui.fg, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView glyphRef = glyph;
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                box.setBackground(shadowFrame(has));
                name.setTextColor(has ? ui.bg : ui.fg);
                if (glyphRef != null) {
                    glyphRef.setTextColor(has ? ui.bg : ui.fg);
                }
                if (img != null) {
                    img.setColorFilter(Ui.mono(has != ui.light));
                }
                pop(box, has);
                focus.changed(box, has);
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = width;
        lp.height = Math.round(ui.dp(86) * cfg.tileScale());
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(10), ui.dp(8));
        box.setLayoutParams(lp);
        return box;
    }

    /** Tuile des listes : cadre fin, icône (ou glyphe si art est null) centrée, nom dessous. */
    View small(String label, Drawable art, boolean banner, String glyph, final Focus focus) {
        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setClickable(true);
        box.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(6));
        final int fill = Ui.alpha(ui.bg, cfg.tileAlpha());
        box.setBackground(ui.stroked(fill, ui.dim, 2));
        box.setContentDescription(label);
        float s = cfg.tileScale();

        final ImageView img;
        TextView g = null;
        int ih = Math.round(ui.dp(56) * s);
        if (art != null) {
            img = new ImageView(c);
            img.setImageDrawable(art);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            img.setColorFilter(Ui.mono(ui.light));
            box.addView(img, new LinearLayout.LayoutParams(banner ? Math.round(ui.dp(132) * s) : ih, ih));
        } else {
            img = null;
            g = ui.text(glyph == null ? "[?]" : glyph, 26, ui.fg, true);
            g.setGravity(Gravity.CENTER);
            box.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ih));
        }

        final TextView name = ui.text(label.toUpperCase(Locale.ROOT), 11, ui.fg, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, ui.dp(6), 0, 0);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView gRef = g;
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                box.setBackground(ui.stroked(has ? ui.fg : fill, has ? ui.fg : ui.dim, 2));
                name.setTextColor(has ? ui.bg : ui.fg);
                if (gRef != null) {
                    gRef.setTextColor(has ? ui.bg : ui.fg);
                }
                if (img != null) {
                    img.setColorFilter(Ui.mono(has != ui.light));
                }
                pop(box, has);
                focus.changed(box, has);
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = Math.round(ui.dp(160) * s);
        lp.height = Math.round(ui.dp(104) * s);
        lp.setMargins(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        box.setLayoutParams(lp);
        return box;
    }

    /** Grossit la tuile qui a le focus (réglage ZOOM), avec ou sans animation, et fait le clic sonore. */
    void pop(View v, boolean has) {
        float s = has ? cfg.zoom() : 1f;
        int ms = cfg.animMs();
        if (ms == 0) {
            v.setScaleX(s);
            v.setScaleY(s);
        } else {
            v.animate().scaleX(s).scaleY(s).setDuration(ms).start();
        }
        if (has) {
            ui.click(v);
        }
    }

    /** Cadre épais + ombre dure décalée de 5 dp en bas à droite. */
    Drawable shadowFrame(boolean focused) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setColor(ui.fg);
        GradientDrawable box = new GradientDrawable();
        box.setColor(focused ? ui.fg : Ui.alpha(ui.bg, cfg.tileAlpha()));
        box.setStroke(ui.dp(3 * ui.stroke), ui.fg);
        LayerDrawable ld = new LayerDrawable(new Drawable[] {shadow, box});
        ld.setLayerInset(0, ui.dp(5), ui.dp(5), 0, 0);
        ld.setLayerInset(1, 0, 0, ui.dp(5), ui.dp(5));
        return ld;
    }
}
