package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.freetv.launcher.Home.Tick;

/**
 * Base des 20 designs de l'accueil (un fichier DesignNN par design). Home recopie son modèle ici
 * avant chaque image (bind), puis appelle draw() sur la toile virtuelle de 960 x 540.
 * Ne contient que les outils de dessin communs : texte, cadres, couleurs, horloges.
 */
abstract class Design {

    /** Dessine le design ; appeler hit(i, …) pour chaque favori affiché (navigation aux flèches). */
    abstract void draw(Canvas c);

    // ---- modèle (copié depuis Home par bind)
    String clk = "--:--";
    String sub = "";
    String[] dl = {"", ""};
    String date = "";
    String dshort = "";
    String wxl = "";
    String net = "";
    String src = "";
    List<String> apps = new ArrayList<String>();
    List<String> news = new ArrayList<String>();
    List<Tick> tk = new ArrayList<Tick>();
    int minute;
    int sel;
    boolean focused;
    boolean inv;
    boolean oled;
    boolean anim = true;
    float speed = 60f;
    long t0;
    List<RectF> hits = new ArrayList<RectF>();

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF rf = new RectF();
    Shader checker;
    int checkerKey;

    static final Typeface MONO = Typeface.MONOSPACE;
    static final Typeface MONOB = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    static final Typeface SANS = Typeface.SANS_SERIF;
    static final Typeface SANSB = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
    static final Typeface BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
    static final Typeface SERIF = Typeface.SERIF;
    static final Typeface SERIFB = Typeface.create(Typeface.SERIF, Typeface.BOLD);
    static final Typeface GOTH = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC);
    static final Typeface COND = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    static final Typeface TYPE = Typeface.create("serif-monospace", Typeface.NORMAL);

    static final int L = 0;
    static final int C = 1;
    static final int R = 2;

    // ------------------------------------------------------------------ temps

    /** Secondes écoulées (0 si animations coupées : défilements à l'arrêt). */
    float secs() {
        return anim ? (SystemClock.uptimeMillis() - t0) / 1000f : 0f;
    }

    boolean blink() {
        return !anim || ((SystemClock.uptimeMillis() - t0) / 500) % 2 == 0;
    }

    // ------------------------------------------------------------------ outils

    // ------------------------------------------------------------------ outils

    /** Couleur finale : inversion selon le thème, blanc atténué en OLED. Alpha conservé. */
    int col(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        if (inv) {
            r = 255 - r;
            g = 255 - g;
            b = 255 - b;
        }
        if (oled) {
            r = r * 190 / 255;
            g = g * 190 / 255;
            b = b * 190 / 255;
        }
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    boolean cur(int i) {
        return focused && i == sel;
    }

    void hit(int i, float l, float t, float r, float b) {
        while (hits.size() < i) {
            hits.add(new RectF());
        }
        if (hits.size() == i) {
            hits.add(new RectF(l, t, r, b));
        } else {
            hits.get(i).set(l, t, r, b);
        }
    }

    void font(Typeface tf, float size) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setLetterSpacing(0f);
        p.setTextAlign(Paint.Align.LEFT);
    }

    float tw(String s, Typeface tf, float size) {
        font(tf, size);
        return p.measureText(s);
    }

    /** Texte posé par le haut. Renvoie la largeur. */
    float t(Canvas c, String s, float x, float top, float size, Typeface tf, int color, int align) {
        return t(c, s, x, top, size, tf, color, align, 0f);
    }

    float t(Canvas c, String s, float x, float top, float size, Typeface tf, int color, int align, float spacing) {
        if (s == null || s.isEmpty()) {
            return 0f;
        }
        font(tf, size);
        p.setLetterSpacing(spacing);
        p.setColor(col(color));
        p.setTextAlign(align == C ? Paint.Align.CENTER : align == R ? Paint.Align.RIGHT : Paint.Align.LEFT);
        c.drawText(s, x, top - p.ascent() * 0.86f, p);
        float wd = p.measureText(s);
        p.setLetterSpacing(0f);
        p.setTextAlign(Paint.Align.LEFT);
        return wd;
    }

    /** Texte centré verticalement sur cy. */
    float tc(Canvas c, String s, float x, float cy, float size, Typeface tf, int color, int align) {
        if (s == null || s.isEmpty()) {
            return 0f;
        }
        font(tf, size);
        p.setColor(col(color));
        p.setTextAlign(align == C ? Paint.Align.CENTER : align == R ? Paint.Align.RIGHT : Paint.Align.LEFT);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, p);
        float wd = p.measureText(s);
        p.setTextAlign(Paint.Align.LEFT);
        return wd;
    }

    /** Coupe avec « … » pour tenir dans maxW. */
    String fit(String s, float maxW, Typeface tf, float size) {
        if (s == null) {
            return "";
        }
        font(tf, size);
        if (p.measureText(s) <= maxW) {
            return s;
        }
        int n = p.breakText(s, true, Math.max(0f, maxW - p.measureText("…")), null);
        return s.substring(0, Math.max(0, n)).trim() + "…";
    }

    /** Coupe en lignes (au mot), maxLines au plus, la dernière avec « … » si besoin. */
    List<String> wrap(String s, float maxW, Typeface tf, float size, int maxLines) {
        List<String> out = new ArrayList<String>();
        font(tf, size);
        String[] words = s.split(" ");
        StringBuilder line = new StringBuilder();
        int i = 0;
        for (; i < words.length; i++) {
            String tryLine = line.length() == 0 ? words[i] : line + " " + words[i];
            if (p.measureText(tryLine) <= maxW || line.length() == 0) {
                line.setLength(0);
                line.append(tryLine);
            } else {
                out.add(line.toString());
                line.setLength(0);
                line.append(words[i]);
                if (out.size() == maxLines) {
                    break;
                }
            }
        }
        if (out.size() < maxLines && line.length() > 0) {
            out.add(line.toString());
            i = words.length;
        }
        if (i < words.length && !out.isEmpty()) {
            int last = out.size() - 1;
            out.set(last, fit(out.get(last) + " " + words[i], maxW, tf, size));
            if (!out.get(last).endsWith("…")) {
                out.set(last, fit(out.get(last) + "………", maxW, tf, size));
            }
        }
        for (int k = 0; k < out.size(); k++) {
            out.set(k, fit(out.get(k), maxW, tf, size));
        }
        return out;
    }

    /** Écrit un paragraphe ; renvoie le bas du texte. */
    float para(Canvas c, String s, float x, float top, float maxW, float size, float lh, Typeface tf, int color, int maxLines) {
        float y = top;
        for (String line : wrap(s, maxW, tf, size, maxLines)) {
            t(c, line, x, y, size, tf, color, L);
            y += size * lh;
        }
        return y;
    }

    void fill(Canvas c, float l, float t, float r, float b, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(color));
        c.drawRect(l, t, r, b, p);
    }

    /** Cadre tracé à l'intérieur du rectangle. */
    void box(Canvas c, float l, float t, float r, float b, float w, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(col(color));
        c.drawRect(l + w / 2f, t + w / 2f, r - w / 2f, b - w / 2f, p);
        p.setStyle(Paint.Style.FILL);
    }

    void line(Canvas c, float x1, float y1, float x2, float y2, float w, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(col(color));
        c.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    void dash(Canvas c, float x1, float y1, float x2, float y2, float w, int color, float on, float off) {
        p.setPathEffect(new DashPathEffect(new float[] {on, off}, 0));
        line(c, x1, y1, x2, y2, w, color);
        p.setPathEffect(null);
    }

    void dashBox(Canvas c, float l, float t, float r, float b, float w, int color, float on, float off) {
        p.setPathEffect(new DashPathEffect(new float[] {on, off}, 0));
        box(c, l, t, r, b, w, color);
        p.setPathEffect(null);
    }

    void tri(Canvas c, float x, float y, float size, boolean right, int color) {
        path.reset();
        if (right) {
            path.moveTo(x, y);
            path.lineTo(x + size, y + size / 2f);
            path.lineTo(x, y + size);
        } else {
            path.moveTo(x, y);
            path.lineTo(x + size, y);
            path.lineTo(x + size / 2f, y + size);
        }
        path.close();
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(color));
        c.drawPath(path, p);
    }

    /** Bandeau défilant : le texte boucle dans [l, r]. */
    void marquee(Canvas c, String s, float l, float top, float r, float b, float size, Typeface tf, int color) {
        if (s.isEmpty()) {
            return;
        }
        String loop = s + "   ";
        float wd = tw(loop, tf, size);
        c.save();
        c.clipRect(l, top, r, b);
        float off = wd <= 0 ? 0 : (secs() * speed) % wd;
        float cy = (top + b) / 2f;
        for (float x = l - off; x < r; x += wd) {
            tc(c, loop, x, cy, size, tf, color, L);
        }
        c.restore();
    }

    String clockFull() {
        return clk + sub;
    }

    /** Heure + suffixe (AM/PM, secondes) en petit, aligné en haut, comme la maquette. Renvoie la largeur. */
    float clock(Canvas c, float x, float top, float size, Typeface tf, int color, int align, float spacing) {
        float main = tw(clk, tf, size) + spacing * size * clk.length();
        float small = sub.isEmpty() ? 0f : tw(sub.trim(), MONOB, size * 0.26f) + size * 0.06f;
        float total = main + small;
        float x0 = align == C ? x - total / 2f : align == R ? x - total : x;
        t(c, clk, x0, top, size, tf, color, L, spacing);
        if (!sub.isEmpty()) {
            t(c, sub.trim(), x0 + main + size * 0.06f, top + size * 0.08f, size * 0.26f, MONOB, color, L);
        }
        return total;
    }

    String upper(String s) {
        return s.toUpperCase(Locale.getDefault());
    }

    String glyph(int i) {
        String n = apps.get(i);
        String g = "?";
        for (int k = 0; k < n.length(); k++) {
            if (Character.isLetterOrDigit(n.charAt(k))) {
                g = String.valueOf(Character.toUpperCase(n.charAt(k)));
                break;
            }
        }
        return n.trim().endsWith("+") ? g + "+" : g;
    }

    String tkJoin(String sep) {
        StringBuilder sb = new StringBuilder();
        for (Tick x : tk) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(x.line());
        }
        return sb.toString();
    }

    String srcU() {
        return upper(src);
    }

    int na() {
        return Math.min(8, apps.size());
    }

    // ---- police pixel 5 x 7 pour les horloges « 1-bit »
    static final String[] PX = {
        "01110100011001110101110011000101110", // 0
        "00100011000010000100001000010001110", // 1
        "01110100010000100010001000100011111", // 2
        "11111000100010000010000011000101110", // 3
        "00010001100101010010111110001000010", // 4
        "11111100001111000001000011000101110", // 5
        "00110010001000011110100011000101110", // 6
        "11111000010001000100010000100001000", // 7
        "01110100011000101110100011000101110", // 8
        "01110100011000101111000010001001100", // 9
    };

    /** Heure en pixels carrés ; renvoie la largeur. */
    float pixel(Canvas c, String s, float x, float top, float px, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(color));
        float cx = x;
        for (int k = 0; k < s.length(); k++) {
            char ch = s.charAt(k);
            if (ch >= '0' && ch <= '9') {
                String g = PX[ch - '0'];
                for (int i = 0; i < 35; i++) {
                    if (g.charAt(i) == '1') {
                        c.drawRect(cx + (i % 5) * px, top + (i / 5) * px, cx + (i % 5 + 1) * px - 0.5f, top + (i / 5 + 1) * px - 0.5f, p);
                    }
                }
                cx += 6 * px;
            } else if (ch == ':') {
                c.drawRect(cx, top + 1 * px, cx + px * 1.5f, top + 2.5f * px, p);
                c.drawRect(cx, top + 4 * px, cx + px * 1.5f, top + 5.5f * px, p);
                cx += 2.5f * px;
            } else {
                cx += 3 * px;
            }
        }
        return cx - x - px;
    }
}
