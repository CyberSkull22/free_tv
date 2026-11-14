package dev.freetv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Écran d'accueil dessiné : les 20 designs de design-lab/home.html, recopiés en Canvas.
 * Tout est dessiné sur une toile virtuelle de 960 x 540 mise à l'échelle de l'écran, comme la maquette.
 * Les favoris se choisissent aux flèches (OK = lancer, MENU / appui long = actions) ; Bas depuis la
 * dernière ligne mène à la liste complète des applis, placée sous l'écran.
 * Couleurs : noir et blanc uniquement. Le thème CLAIR inverse les designs sombres et SOMBRE inverse
 * les designs clairs (même règle que la maquette) ; OLED atténue le blanc.
 */
final class Home extends View {

    static final String[] NAMES = {
        "TUI NCURSES", "FLIPPER 1-BIT", "GAZETTE", "SWISS POSTER", "BRUTALIST WEB",
        "BLUEPRINT", "TICKET DE CAISSE", "NORTON COMMANDER", "CRT PHOSPHORE", "OSCILLOSCOPE",
        "BUREAU 1-BIT 1984", "MENU RPG", "HUD SCI-FI", "TABLEUR", "UN SEUL PROMPT",
        "TABLEAU KANBAN", "AFFICHE BAUHAUS", "DOSSIER CLASSIFIE", "TABLEAU DES DEPARTS", "RADAR-HORLOGE",
    };
    /** Designs clairs d'origine (papier, affiche…). */
    private static final boolean[] LIGHT = {
        false, false, true, true, true, false, false, false, false, false,
        true, false, false, true, false, false, true, true, false, false,
    };
    static final int COUNT = NAMES.length;

    interface Listener {
        void onLaunch(int i);
        void onMenu(int i);
        void onSelect(int i);
    }

    static final class Tick {
        final String s;
        final String p;
        final double c;

        Tick(String s, String p, double c) {
            this.s = s;
            this.p = p;
            this.c = c;
        }

        String pct() {
            return (c >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", c) + "%";
        }

        String line() {
            return s + " " + p + " " + pct();
        }
    }

    // ---- modèle (rempli par MainActivity)
    private int design;
    private String clk = "--:--";
    private String sub = "";
    private String[] dl = {"", ""};
    private String date = "";
    private String dshort = "";
    private String wxl = "";
    private String net = "";
    private String src = "";
    private final List<String> apps = new ArrayList<String>();
    private final List<String> news = new ArrayList<String>();
    private final List<Tick> tk = new ArrayList<Tick>();
    private int minute;

    private int sel;
    private Listener listener;
    private boolean inv;
    private boolean oled;
    private boolean anim = true;
    private float speed = 60f;
    private boolean running;
    private final long t0 = SystemClock.uptimeMillis();

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final List<RectF> hits = new ArrayList<RectF>();
    private Shader checker;
    private int checkerKey;

    private static final Typeface MONO = Typeface.MONOSPACE;
    private static final Typeface MONOB = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    private static final Typeface SANS = Typeface.SANS_SERIF;
    private static final Typeface SANSB = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
    private static final Typeface BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
    private static final Typeface SERIF = Typeface.SERIF;
    private static final Typeface SERIFB = Typeface.create(Typeface.SERIF, Typeface.BOLD);
    private static final Typeface GOTH = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC);
    private static final Typeface COND = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private static final Typeface TYPE = Typeface.create("serif-monospace", Typeface.NORMAL);

    private static final int L = 0;
    private static final int C = 1;
    private static final int R = 2;

    Home(Context c) {
        super(c);
        setFocusable(true);
        setFocusableInTouchMode(false);
        setClickable(true);
        setLongClickable(true);
        setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (listener != null && sel < apps.size()) {
                    listener.onMenu(sel);
                }
                return true;
            }
        });
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (listener != null && sel < apps.size()) {
                    listener.onLaunch(sel);
                }
            }
        });
        setContentDescription("ACCUEIL");
    }

    // ------------------------------------------------------------------ API

    void setListener(Listener l) {
        listener = l;
    }

    void setStyle(int design, boolean lightTheme, boolean oledTheme, boolean animate, float pxPerSec) {
        this.design = Math.max(0, Math.min(COUNT - 1, design));
        inv = lightTheme != LIGHT[this.design];
        oled = oledTheme;
        anim = animate;
        speed = pxPerSec;
        invalidate();
        kick();
    }

    void setTime(String clk, String sub, String[] dl, String date, String dshort, int minute) {
        this.clk = clk;
        this.sub = sub;
        this.dl = dl;
        this.date = date;
        this.dshort = dshort;
        this.minute = minute;
        invalidate();
    }

    void setStatus(String wxl, String net) {
        this.wxl = wxl;
        this.net = net;
        invalidate();
    }

    void setApps(List<String> labels) {
        apps.clear();
        apps.addAll(labels);
        if (sel >= apps.size()) {
            sel = Math.max(0, apps.size() - 1);
        }
        invalidate();
    }

    void setFeeds(String src, List<String> news, List<Tick> tk) {
        this.src = src;
        this.news.clear();
        this.news.addAll(news);
        this.tk.clear();
        this.tk.addAll(tk);
        invalidate();
    }

    int selected() {
        return sel;
    }

    void select(int i) {
        if (i >= 0 && i < apps.size()) {
            sel = i;
            invalidate();
        }
    }

    /** Animation seulement quand l'accueil est affiché (activité au premier plan). */
    void setRunning(boolean r) {
        running = r;
        kick();
    }

    // ------------------------------------------------------------------ taille et touches

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int h = Math.min(Math.round(w * 9f / 16f), screenH);
        setMeasuredDimension(w, Math.max(1, h));
    }

    @Override
    protected void onFocusChanged(boolean gain, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(gain, dir, prev);
        invalidate();
        if (gain && listener != null && sel < apps.size()) {
            listener.onSelect(sel);
        }
    }

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        int dx = 0;
        int dy = 0;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: dx = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dx = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: dy = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dy = 1; break;
            default: return super.onKeyDown(k, e);
        }
        int n = Math.min(apps.size(), hits.size());
        if (n == 0) {
            return dy < 0 || dx != 0; // rien à choisir : Bas mène à la liste
        }
        int next;
        if (design == 19 && dx != 0) {
            next = (sel + dx + n) % n; // radar : gauche / droite tournent autour du cadran
        } else {
            next = nearest(n, dx, dy);
        }
        if (next < 0) {
            return dy <= 0; // Bas sans voisin : la liste des applis prend le focus
        }
        sel = next;
        invalidate();
        if (listener != null) {
            listener.onSelect(sel);
        }
        playSoundEffect(android.view.SoundEffectConstants.getContantForFocusDirection(
            dx < 0 ? FOCUS_LEFT : dx > 0 ? FOCUS_RIGHT : dy < 0 ? FOCUS_UP : FOCUS_DOWN));
        return true;
    }

    /** Voisin le plus proche dans la direction demandée (distance principale + 2 x écart latéral). */
    private int nearest(int n, int dx, int dy) {
        if (sel >= n) {
            return 0;
        }
        RectF a = hits.get(sel);
        float ax = a.centerX();
        float ay = a.centerY();
        int best = -1;
        float score = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (i == sel) {
                continue;
            }
            RectF b = hits.get(i);
            float bx = b.centerX() - ax;
            float by = b.centerY() - ay;
            float main = dx != 0 ? bx * dx : by * dy;
            float side = Math.abs(dx != 0 ? by : bx);
            if (main <= 4f) {
                continue;
            }
            float s = main + side * 2f;
            if (s < score) {
                score = s;
                best = i;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ animation

    private boolean animated() {
        switch (design) {
            case 4: case 7: case 8: case 9: case 10: case 11: case 12: case 14: case 18: case 19:
                return true;
            default:
                return false;
        }
    }

    /** Images par seconde : défilements et radar fluides, curseurs clignotants à 2 i/s. */
    private long frameMs() {
        switch (design) {
            case 4: case 7: case 9: case 10: case 19:
                return 40;
            default:
                return 250;
        }
    }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            invalidate();
            kick();
        }
    };

    private void kick() {
        removeCallbacks(frame);
        if (running && anim && animated() && isAttachedToWindow()) {
            postDelayed(frame, frameMs());
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        kick();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        super.onDetachedFromWindow();
    }

    /** Secondes écoulées (0 si animations coupées : défilements à l'arrêt). */
    private float secs() {
        return anim ? (SystemClock.uptimeMillis() - t0) / 1000f : 0f;
    }

    private boolean blink() {
        return !anim || ((SystemClock.uptimeMillis() - t0) / 500) % 2 == 0;
    }

    // ------------------------------------------------------------------ dessin

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w / 960f, h / 540f);
        hits.clear();
        p.reset();
        p.setAntiAlias(true);
        c.drawColor(col(bgOf()));
        c.save();
        c.translate((w - 960f * s) / 2f, (h - 540f * s) / 2f);
        c.scale(s, s);
        c.clipRect(0, 0, 960, 540);
        switch (design) {
            case 0: d1(c); break;
            case 1: d2(c); break;
            case 2: d3(c); break;
            case 3: d4(c); break;
            case 4: d5(c); break;
            case 5: d6(c); break;
            case 6: d7(c); break;
            case 7: d8(c); break;
            case 8: d9(c); break;
            case 9: d10(c); break;
            case 10: d11(c); break;
            case 11: d12(c); break;
            case 12: d13(c); break;
            case 13: d14(c); break;
            case 14: d15(c); break;
            case 15: d16(c); break;
            case 16: d17(c); break;
            case 17: d18(c); break;
            case 18: d19(c); break;
            default: d20(c); break;
        }
        c.restore();
    }

    private int bgOf() {
        switch (design) {
            case 1: return 0xFF1A1A1A;
            case 2: return 0xFFF1EFE9;
            case 3: case 4: case 10: case 13: return 0xFFFFFFFF;
            case 8: return 0xFF040404;
            case 16: return 0xFFF4F4F4;
            case 17: return 0xFFD9D9D9;
            case 18: return 0xFF0B0B0B;
            default: return 0xFF000000;
        }
    }

    // ------------------------------------------------------------------ outils

    /** Couleur finale : inversion selon le thème, blanc atténué en OLED. Alpha conservé. */
    private int col(int argb) {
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

    private boolean cur(int i) {
        return isFocused() && i == sel;
    }

    private void hit(int i, float l, float t, float r, float b) {
        while (hits.size() < i) {
            hits.add(new RectF());
        }
        if (hits.size() == i) {
            hits.add(new RectF(l, t, r, b));
        } else {
            hits.get(i).set(l, t, r, b);
        }
    }

    private void font(Typeface tf, float size) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setLetterSpacing(0f);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private float tw(String s, Typeface tf, float size) {
        font(tf, size);
        return p.measureText(s);
    }

    /** Texte posé par le haut. Renvoie la largeur. */
    private float t(Canvas c, String s, float x, float top, float size, Typeface tf, int color, int align) {
        return t(c, s, x, top, size, tf, color, align, 0f);
    }

    private float t(Canvas c, String s, float x, float top, float size, Typeface tf, int color, int align, float spacing) {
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
    private float tc(Canvas c, String s, float x, float cy, float size, Typeface tf, int color, int align) {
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
    private String fit(String s, float maxW, Typeface tf, float size) {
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
    private List<String> wrap(String s, float maxW, Typeface tf, float size, int maxLines) {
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
    private float para(Canvas c, String s, float x, float top, float maxW, float size, float lh, Typeface tf, int color, int maxLines) {
        float y = top;
        for (String line : wrap(s, maxW, tf, size, maxLines)) {
            t(c, line, x, y, size, tf, color, L);
            y += size * lh;
        }
        return y;
    }

    private void fill(Canvas c, float l, float t, float r, float b, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(color));
        c.drawRect(l, t, r, b, p);
    }

    /** Cadre tracé à l'intérieur du rectangle. */
    private void box(Canvas c, float l, float t, float r, float b, float w, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(col(color));
        c.drawRect(l + w / 2f, t + w / 2f, r - w / 2f, b - w / 2f, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2, float w, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(col(color));
        c.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void dash(Canvas c, float x1, float y1, float x2, float y2, float w, int color, float on, float off) {
        p.setPathEffect(new DashPathEffect(new float[] {on, off}, 0));
        line(c, x1, y1, x2, y2, w, color);
        p.setPathEffect(null);
    }

    private void dashBox(Canvas c, float l, float t, float r, float b, float w, int color, float on, float off) {
        p.setPathEffect(new DashPathEffect(new float[] {on, off}, 0));
        box(c, l, t, r, b, w, color);
        p.setPathEffect(null);
    }

    private void tri(Canvas c, float x, float y, float size, boolean right, int color) {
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
    private void marquee(Canvas c, String s, float l, float top, float r, float b, float size, Typeface tf, int color) {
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

    private String clockFull() {
        return clk + sub;
    }

    /** Heure + suffixe (AM/PM, secondes) en petit, aligné en haut, comme la maquette. Renvoie la largeur. */
    private float clock(Canvas c, float x, float top, float size, Typeface tf, int color, int align, float spacing) {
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

    private String upper(String s) {
        return s.toUpperCase(Locale.getDefault());
    }

    private String glyph(int i) {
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

    private String tkJoin(String sep) {
        StringBuilder sb = new StringBuilder();
        for (Tick x : tk) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(x.line());
        }
        return sb.toString();
    }

    private String srcU() {
        return upper(src);
    }

    private int na() {
        return Math.min(8, apps.size());
    }

    // ---- police pixel 5 x 7 pour les horloges « 1-bit »
    private static final String[] PX = {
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
    private float pixel(Canvas c, String s, float x, float top, float px, int color) {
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

    // ------------------------------------------------------------------ 01 TUI NCURSES

    private static final String[] BD = {
        "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111",
    };

    private void d1(Canvas c) {
        final int W = 90;
        float cw = 10f;
        float size = 16f * cw / tw("M", MONO, 16f);
        float lh = 21f;
        float x0 = 20f;
        float y = 14f;
        int fg = 0xFFFFFFFF;
        float right = x0 + (W + 1.5f) * cw;
        float left = x0 + 0.5f * cw;

        // haut : ─[ FREE_TV ]──── [ PARIS 12C · EN LIGNE ]─
        float mid = y + lh / 2f;
        float top = mid;
        line(c, left, mid, right, mid, 1.5f, fg);
        String hd = "[ FREE_TV ]";
        String rd = "[ " + (wxl.isEmpty() ? "" : upper(wxl) + " · ") + net + " ]";
        fill(c, x0 + 2 * cw, y, x0 + (2 + hd.length()) * cw, y + lh, 0xFF000000);
        t(c, hd, x0 + 2 * cw, y + 2, size, MONO, fg, L);
        float rx = x0 + (W - rd.length()) * cw;
        fill(c, rx, y, rx + rd.length() * cw, y + lh, 0xFF000000);
        t(c, rd, rx, y + 2, size, MONO, fg, L);
        y += lh * 2;

        // horloge en blocs (chaque pixel = 2 cellules)
        float bx = x0 + 3 * cw;
        float col0 = bx;
        p.setColor(col(fg));
        for (int k = 0; k < clk.length(); k++) {
            char ch = clk.charAt(k);
            if (ch >= '0' && ch <= '9') {
                String g = BD[ch - '0'];
                for (int i = 0; i < 15; i++) {
                    if (g.charAt(i) == '1') {
                        fill(c, col0 + (i % 3) * 2 * cw, y + (i / 3) * lh + 1, col0 + (i % 3 + 1) * 2 * cw, y + (i / 3 + 1) * lh - 1, fg);
                    }
                }
                col0 += 8 * cw;
            } else if (ch == ':') {
                fill(c, col0, y + lh + 1, col0 + 2 * cw, y + 2 * lh - 1, fg);
                fill(c, col0, y + 3 * lh + 1, col0 + 2 * cw, y + 4 * lh - 1, fg);
                col0 += 4 * cw;
            }
        }
        String[] side = {sub.trim(), upper(dl[0]), dl.length > 1 ? upper(dl[1]) : ""};
        for (int i = 0; i < side.length; i++) {
            t(c, side[i], x0 + 49 * cw, y + i * lh + 3, size, MONOB, fg, L);
        }
        y += lh * 5;

        y = tuiSep(c, "FAVORIS", x0, y, lh, cw, size, W, fg);
        int n = na();
        for (int i = 0; i < n; i++) {
            float l = x0 + (2 + i * 11) * cw;
            float r = l + 10 * cw;
            float t = y + lh / 2f;
            float b = y + lh * 2.5f;
            if (cur(i)) {
                fill(c, l, t - 4, r, b + 4, fg);
            }
            box(c, l + cw / 2f, t, r - cw / 2f, b, 1.5f, cur(i) ? 0xFF000000 : fg);
            String nm = apps.get(i);
            nm = nm.length() > 8 ? nm.substring(0, 7) + "." : nm;
            t(c, nm, l + cw, y + lh + 2, size, MONO, cur(i) ? 0xFF000000 : fg, L);
            hit(i, l, t, r, b);
        }
        y += lh * 3;

        if (!news.isEmpty()) {
            y = tuiSep(c, srcU() + " (RSS)", x0, y, lh, cw, size, W, fg);
            for (String s : news) {
                fill(c, x0 + 1.4f * cw, y + 3, x0 + 2f * cw, y + lh - 3, fg);
                t(c, fit(s, (W - 4) * cw, MONO, size), x0 + 3 * cw, y + 2, size, MONO, fg, L);
                y += lh;
            }
        }
        if (!tk.isEmpty()) {
            y = tuiSep(c, "MARCHES", x0, y, lh, cw, size, W, fg);
            for (int i = 0; i < tk.size(); i += 3) {
                for (int j = i; j < Math.min(tk.size(), i + 3); j++) {
                    t(c, tk.get(j).line(), x0 + (2 + (j - i) * 29) * cw, y + 2, size, MONO, fg, L);
                }
                y += lh;
            }
        }
        float bot = y + lh / 2f;
        line(c, left, bot, right, bot, 1.5f, fg);
        String k = "[ <-> choisir · OK lancer · MENU actions · BAS toutes les applis ]";
        fill(c, x0 + 2 * cw, y, x0 + (2 + k.length()) * cw, y + lh, 0xFF000000);
        t(c, k, x0 + 2 * cw, y + 2, size, MONO, fg, L);
        line(c, left, top, left, bot, 1.5f, fg);
        line(c, right, top, right, bot, 1.5f, fg);
    }

    private float tuiSep(Canvas c, String title, float x0, float y, float lh, float cw, float size, int w, int fg) {
        float mid = y + lh / 2f;
        line(c, x0 + 0.5f * cw, mid, x0 + (w + 1.5f) * cw, mid, 1.5f, fg);
        String s = " " + title + " ";
        fill(c, x0 + 2 * cw, y, x0 + (2 + s.length()) * cw, y + lh, 0xFF000000);
        t(c, s, x0 + 2 * cw, y + 2, size, MONOB, fg, L);
        return y + lh;
    }

    // ------------------------------------------------------------------ 02 FLIPPER 1-BIT

    private void d2(Canvas c) {
        int ink = 0xFF000000;
        int paper = 0xFFFFFFFF;
        fill(c, 57, 47, 903, 493, paper);
        fill(c, 60, 50, 900, 490, ink);
        fill(c, 68, 58, 892, 482, paper);
        // barre d'état
        fill(c, 68, 58, 892, 86, ink);
        tc(c, "FREE_TV", 80, 72, 20, MONOB, paper, L);
        tc(c, (wxl.isEmpty() ? "" : upper(wxl) + " · ") + net, 880, 72, 20, MONOB, paper, R);
        // horloge pixel + date
        float cw = pixel(c, clk, 84, 98, 13, ink);
        float dx = 84 + cw + 34;
        if (!sub.isEmpty()) {
            t(c, sub.trim(), 84 + cw + 8, 98, 20, MONOB, ink, L);
            dx += 40;
        }
        float dy = 108;
        for (String d : dl) {
            t(c, upper(d), dx, dy, 30, MONOB, ink, L);
            dy += 36;
        }
        // favoris 4 x 2
        float gl = 74;
        float gr = 886;
        float gt = 198;
        float gb = 402;
        float gw = (gr - gl - 30) / 4f;
        float gh = (gb - gt - 10) / 2f;
        for (int i = 0; i < na(); i++) {
            float l = gl + (i % 4) * (gw + 10);
            float t = gt + (i / 4) * (gh + 10);
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, t + gh, ink);
            }
            box(c, l, t, l + gw, t + gh, 4, ink);
            tc(c, glyph(i), l + 12, t + gh / 2f, 30, MONOB, on ? paper : ink, L);
            tc(c, fit(apps.get(i), gw - 64, MONOB, 24), l + 54, t + gh / 2f, 24, MONOB, on ? paper : ink, L);
            hit(i, l, t, l + gw, t + gh);
        }
        // ticker
        line(c, 74, 410, 886, 410, 4, ink);
        if (!news.isEmpty()) {
            t(c, fit(srcU() + " · " + news.get(0), 806, MONO, 22), 78, 418, 22, MONO, ink, L);
        }
        if (!tk.isEmpty()) {
            t(c, fit(tkJoin("  "), 806, MONO, 22), 78, 448, 22, MONO, ink, L);
        }
    }

    // ------------------------------------------------------------------ 03 GAZETTE

    private void d3(Canvas c) {
        int ink = 0xFF111111;
        int paper = 0xFFF1EFE9;
        t(c, "The FREE_TV Gazette", 28, 18, 54, GOTH, ink, L);
        String ed = "Édition de " + clk.replace(':', 'h') + (sub.isEmpty() ? "" : " " + sub.trim());
        t(c, ed, 932, 16, 30, SERIFB, ink, R);
        t(c, "PRIX : GRATUIT", 932, 52, 12, MONO, ink, R, 0.15f);
        line(c, 28, 80, 932, 80, 1.5f, ink);
        line(c, 28, 85, 932, 85, 1.5f, ink);
        t(c, upper(date), 28, 92, 14, MONO, ink, L, 0.12f);
        t(c, upper(wxl), 480, 92, 14, MONO, ink, C, 0.12f);
        t(c, "VOL. I · NO. 317", 932, 92, 14, MONO, ink, R, 0.12f);
        line(c, 28, 114, 932, 114, 1, ink);
        float gw = (904 - 30) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 28 + (i % 4) * (gw + 10);
            float t = 124 + (i / 4) * 102;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, t + 92, ink);
            }
            box(c, l, t, l + gw, t + 92, 3, ink);
            t(c, "N° " + (i + 1), l + 12, t + 10, 18, MONO, on ? paper : ink, L);
            t(c, fit(apps.get(i), gw - 24, SERIFB, 30), l + 12, t + 52, 30, SERIFB, on ? paper : ink, L);
            hit(i, l, t, l + gw, t + 92);
        }
        float ny = 330;
        if (!news.isEmpty()) {
            line(c, 28, ny, 932, ny, 2, ink);
            int n = news.size();
            float cwid = 904f / n;
            for (int i = 0; i < n; i++) {
                float l = 28 + i * cwid;
                if (i > 0) {
                    line(c, l, ny + 4, l, ny + 130, 1, ink);
                }
                t(c, (i == 0 ? "À LA UNE · " : "") + srcU(), l + 12, ny + 10, 11, MONO, ink, L, 0.15f);
                para(c, news.get(i), l + 12, ny + 30, cwid - 24, n == 1 ? 26 : 19, 1.15f, SERIFB, ink, 4);
            }
        }
        if (!tk.isEmpty()) {
            fill(c, 28, 496, 932, 528, ink);
            tc(c, fit("BOURSE > " + tkJoin("  ·  "), 884, MONO, 18), 38, 512, 18, MONO, paper, L);
        }
    }

    // ------------------------------------------------------------------ 04 SWISS POSTER

    private void d4(Canvas c) {
        int k = 0xFF000000;
        float big = clk.length() > 4 ? 140 : 156;
        clock(c, 26, 22, big, BLACK, k, L, -0.05f);
        float y = 196;
        for (String d : dl) {
            t(c, d, 30, y, 36, SANSB, k, L, -0.02f);
            y += 40;
        }
        if (!wxl.isEmpty()) {
            t(c, wxl, 30, y + 6, 20, SANS, k, L);
        }
        for (int i = 0; i < na(); i++) {
            float t = 18 + i * 49;
            line(c, 520, t + 1, 930, t + 1, 2, k);
            t(c, "0" + (i + 1), 520, t + 18, 16, SANS, k, L);
            float x = 560;
            if (cur(i)) {
                fill(c, x, t + 16, x + 18, t + 34, k);
                x += 28;
                t(c, "→", 930, t + 10, 30, SANSB, k, R);
            }
            t(c, fit(apps.get(i), 330, SANSB, 30), x, t + 10, 30, SANSB, k, L, -0.02f);
            hit(i, 520, t, 930, t + 49);
        }
        if (!news.isEmpty() || !tk.isEmpty()) {
            fill(c, 30, 448, 930, 456, k);
            if (!news.isEmpty()) {
                float wsrc = t(c, srcU(), 30, 464, 19, SANSB, k, L) + 8;
                t(c, fit(news.get(0), 900 - wsrc, SANS, 19), 30 + wsrc, 464, 19, SANS, k, L);
            }
            if (!tk.isEmpty()) {
                float slot = 900f / tk.size();
                for (int i = 0; i < tk.size(); i++) {
                    Tick x = tk.get(i);
                    t(c, x.s + " " + x.p + " " + (x.c >= 0 ? "+" : "-"), 30 + i * slot, 494, 17, MONOB, k, L);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 05 BRUTALIST WEB

    private void d5(Canvas c) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        float cwid = tw(clk, BLACK, 128) * 0.95f + (sub.isEmpty() ? 0 : tw(sub.trim(), MONOB, 33) + 8) + 32;
        fill(c, 20, 14, 20 + cwid, 142, k);
        clock(c, 36, 20, 128, BLACK, wh, L, -0.05f);
        float dl0 = 20 + cwid + 18;
        box(c, dl0, 14, 940, 142, 6, k);
        t(c, fit(upper(dshort), 940 - dl0 - 32, BLACK, 40), dl0 + 16, 38, 40, BLACK, k, L);
        t(c, fit((wxl.isEmpty() ? "" : wxl + " · ") + net, 940 - dl0 - 32, SANSB, 20), dl0 + 16, 92, 20, SANSB, k, L);
        float gw = (920 - 54) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 20 + (i % 4) * (gw + 18);
            float t = 160 + (i / 4) * 112;
            boolean on = cur(i);
            fill(c, l + 8, t + 8, l + gw + 8, t + 94 + 8, k);
            fill(c, l, t, l + gw, t + 94, on ? k : wh);
            box(c, l, t, l + gw, t + 94, 6, k);
            t(c, glyph(i), l + 14, t + 12, 24, BLACK, on ? wh : k, L);
            t(c, fit(upper(apps.get(i)), gw - 28, BLACK, 26), l + 14, t + 56, 26, BLACK, on ? wh : k, L);
            hit(i, l, t, l + gw, t + 94);
        }
        List<String[]> ms = new ArrayList<String[]>();
        if (!news.isEmpty()) {
            StringBuilder sb = new StringBuilder("* " + srcU() + " * ");
            for (String s : news) {
                sb.append(s).append(" * ");
            }
            ms.add(new String[] {"", sb.toString()});
        }
        if (!tk.isEmpty()) {
            ms.add(new String[] {"k", tkJoin(" * ") + " * "});
        }
        for (int i = 0; i < ms.size(); i++) {
            float b = 540 - 6 - (ms.size() - 1 - i) * 48;
            float t = b - 50;
            boolean dark = "k".equals(ms.get(i)[0]);
            fill(c, 0, t, 960, b, dark ? k : wh);
            fill(c, 0, t, 960, t + 6, k);
            fill(c, 0, b - 6, 960, b, k);
            marquee(c, ms.get(i)[1], 0, t + 6, 960, b - 6, 24, SANSB, dark ? wh : k);
        }
    }

    // ------------------------------------------------------------------ 06 BLUEPRINT

    private void d6(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        for (int x = 0; x <= 960; x += 20) {
            line(c, x, 0, x, 540, 1, 0xFF1C1C1C);
        }
        for (int y = 0; y <= 540; y += 20) {
            line(c, 0, y, 960, y, 1, 0xFF1C1C1C);
        }
        box(c, 0, 0, 960, 540, 2, wh);
        line(c, 50, 16, 450, 16, 1, wh);
        line(c, 50, 12, 50, 21, 1, wh);
        line(c, 450, 12, 450, 21, 1, wh);
        t(c, "COTE : HEURE LOCALE", 250, 19, 14, MONO, wh, C);
        clock(c, 46, 42, 150, MONO, wh, L, 0.04f);
        t(c, fit(upper(date) + (wxl.isEmpty() ? "" : " · " + upper(wxl)), 620, MONO, 26), 50, 200, 26, MONO, wh, L, 0.08f);
        float gw = (620 - 42) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 50 + (i % 4) * (gw + 14);
            float t = 250 + (i / 4) * 114;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, t + 100, wh);
            }
            box(c, l, t, l + gw, t + 100, 1, wh);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            p.setColor(col(on ? k : wh));
            c.drawCircle(l + gw - 18, t + 18, 12, p);
            p.setStyle(Paint.Style.FILL);
            tc(c, String.valueOf(i + 1), l + gw - 18, t + 18, 14, MONO, on ? k : wh, C);
            t(c, glyph(i), l + 12, t + 12, 38, MONO, on ? k : wh, L);
            t(c, fit(apps.get(i), gw - 24, MONO, 18), l + 12, t + 66, 18, MONO, on ? k : wh, L);
            hit(i, l, t, l + gw, t + 100);
        }
        // cartouche
        box(c, 686, 24, 936, 140, 2, wh);
        fill(c, 686, 24, 936, 48, wh);
        tc(c, "CARTOUCHE", 694, 36, 15, MONO, k, L);
        String[] rows = {"FREE_TV — ACCUEIL", net, "REV A · FEUILLE 1/1"};
        for (int i = 0; i < rows.length; i++) {
            float y = 48 + i * 30;
            if (i > 0) {
                line(c, 686, y, 936, y, 1, wh);
            }
            tc(c, fit(rows[i], 234, MONO, 15), 694, y + 15, 15, MONO, wh, L);
        }
        if (!news.isEmpty()) {
            float y = 246;
            t(c, "FLUX " + srcU(), 694, y, 15, MONOB, wh, L);
            y += 20;
            for (int i = 0; i < news.size(); i++) {
                y = para(c, (i + 1) + ". " + news.get(i), 694, y, 234, 15, 1.25f, MONO, wh, 3) + 4;
            }
            box(c, 686, 238, 936, Math.min(y + 6, 480), 1, wh);
        }
        if (!tk.isEmpty()) {
            line(c, 50, 500, 936, 500, 1, wh);
            float slot = 886f / tk.size();
            for (int i = 0; i < tk.size(); i++) {
                t(c, fit(tk.get(i).line(), slot - 8, MONO, 15), 50 + i * slot, 508, 15, MONO, wh, L);
            }
        }
    }

    // ------------------------------------------------------------------ 07 TICKET DE CAISSE

    private void d7(Canvas c) {
        for (int x = 0; x < 960; x += 10) {
            line(c, x + 0.5f, 0, x + 0.5f, 540, 1, 0xFF111111);
        }
        boolean two = !news.isEmpty() || !tk.isEmpty();
        float l1 = two ? 36 : 260;
        receipt(c, l1, true);
        if (two) {
            receipt(c, 484, false);
        }
    }

    private void receipt(Canvas c, float l, boolean main) {
        int ink = 0xFF111111;
        int paper = 0xFFFAFAFA;
        float r = l + 440;
        fill(c, l, 14, r, 540, paper);
        float x = l + 24;
        float xr = r - 24;
        float cx = (l + r) / 2f;
        float y = 26;
        t(c, main ? "FREE_TV" : "INFOS", cx, y, 36, MONOB, ink, C, 0.15f);
        y += 42;
        String line2 = main ? upper(date) + (wxl.isEmpty() ? "" : " · " + upper(wxl)) : "SOURCE : " + srcU();
        t(c, fit(line2, 390, TYPE, 18), cx, y, 18, TYPE, ink, C);
        y += 26;
        if (main) {
            clock(c, cx, y, 88, MONOB, ink, C, 0.02f);
            y += 96;
        }
        dash(c, x, y, xr, y, 2, ink, 6, 4);
        y += 10;
        if (main) {
            for (int i = 0; i < na(); i++) {
                boolean on = cur(i);
                if (on) {
                    fill(c, x - 6, y, xr + 6, y + 37, ink);
                }
                int fg = on ? paper : ink;
                float wl = t(c, fit((i + 1) + " " + upper(apps.get(i)), 300, TYPE, 25), x, y + 5, 25, TYPE, fg, L);
                float wg = tw(glyph(i), TYPE, 25);
                t(c, glyph(i), xr, y + 5, 25, TYPE, fg, R);
                p.setPathEffect(new DashPathEffect(new float[] {3, 4}, 0));
                line(c, x + wl + 6, y + 28, xr - wg - 6, y + 28, 3, fg);
                p.setPathEffect(null);
                hit(i, x - 6, y, xr + 6, y + 37);
                y += 39;
            }
        } else {
            for (int i = 0; i < news.size(); i++) {
                y = para(c, (i + 1) + ". " + news.get(i), x, y, 392, 18, 1.2f, TYPE, ink, 2) + 8;
            }
            if (!news.isEmpty() && !tk.isEmpty()) {
                dash(c, x, y, xr, y, 2, ink, 6, 4);
                y += 10;
            }
            if (!tk.isEmpty()) {
                t(c, "BOURSE", cx, y, 18, TYPE, ink, C);
                y += 26;
                for (Tick k : tk) {
                    float wl = t(c, k.s, x, y, 22, TYPE, ink, L);
                    String v = k.p + " " + k.pct();
                    float wv = t(c, v, xr, y, 22, TYPE, ink, R);
                    p.setPathEffect(new DashPathEffect(new float[] {3, 4}, 0));
                    line(c, x + wl + 6, y + 22, xr - wv - 6, y + 22, 3, ink);
                    p.setPathEffect(null);
                    y += 31;
                }
            }
        }
        dash(c, x, y + 2, xr, y + 2, 2, ink, 6, 4);
        y += 12;
        // code-barres
        float bx = x + 14;
        int[] bars = {3, 2, 1, 4, 2, 1, 3, 1, 2, 2, 1, 3};
        int k = 0;
        while (bx < xr - 14) {
            int wdt = bars[k % bars.length];
            if (k % 2 == 0) {
                fill(c, bx, y, bx + wdt, y + 36, ink);
            }
            bx += wdt + 1;
            k++;
        }
    }

    // ------------------------------------------------------------------ 08 NORTON COMMANDER

    private void d8(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        fill(c, 0, 0, 960, 26, wh);
        String bar = tk.isEmpty() ? "FREE_TV > Left  Files  Commands  Options  Right" : "FREE_TV > " + tkJoin(" | ") + " | ";
        if (tk.isEmpty()) {
            tc(c, bar, 12, 13, 20, MONOB, k, L);
        } else {
            marquee(c, bar, 0, 0, 960, 26, 20, MONOB, k);
        }
        float top = 40;
        float bot = 512;
        nortonPanel(c, 10, top, 474, bot, "[ Favoris ]");
        nortonPanel(c, 486, top, 950, bot, "[ Heure ]");
        for (int i = 0; i < na(); i++) {
            float y = top + 20 + i * 40;
            boolean on = cur(i);
            if (on) {
                fill(c, 20, y, 464, y + 40, wh);
            }
            tc(c, fit(apps.get(i), 360, MONO, 27), 28, y + 20, 27, MONO, on ? k : wh, L);
            tc(c, "F" + (i + 1), 456, y + 20, 27, MONO, on ? 0xFF555555 : 0xFF999999, R);
            hit(i, 20, y, 464, y + 40);
        }
        clock(c, 718, top + 26, 112, MONO, wh, C, 0f);
        t(c, fit(date + (wxl.isEmpty() ? "" : " · " + wxl), 440, MONO, 22), 718, top + 150, 22, MONO, wh, C);
        if (!news.isEmpty()) {
            float y = top + 196;
            t(c, srcU(), 500, y, 17, MONOB, wh, L);
            y += 24;
            for (String s : news) {
                y = para(c, "> " + s, 500, y, 436, 17, 1.25f, MONO, wh, 3) + 4;
            }
        }
        float slot = 960f / 8f;
        for (int i = 0; i < 8; i++) {
            float x = i * slot + 4;
            fill(c, x, 520, x + 14, 538, wh);
            tc(c, String.valueOf(i + 1), x + 7, 529, 15, MONOB, k, C);
            if (i < apps.size()) {
                tc(c, fit(apps.get(i), slot - 24, MONO, 15), x + 18, 529, 15, MONO, wh, L);
            }
        }
    }

    private void nortonPanel(Canvas c, float l, float t, float r, float b, String title) {
        int wh = 0xFFFFFFFF;
        box(c, l, t, r, b, 1.3f, wh);
        box(c, l + 3, t + 3, r - 3, b - 3, 1.3f, wh);
        float w = tw(title, MONOB, 20) + 20;
        float cx = (l + r) / 2f;
        fill(c, cx - w / 2f, t - 12, cx + w / 2f, t + 12, 0xFF000000);
        tc(c, title, cx, t, 20, MONOB, wh, C);
    }

    // ------------------------------------------------------------------ 09 CRT PHOSPHORE

    private void d9(Canvas c) {
        int fg = 0xFFEEEEEE;
        p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
        clock(c, 32, 18, 180, MONO, fg, L, 0.04f);
        float y = 54;
        List<String> d = new ArrayList<String>();
        for (String s : dl) {
            d.add(upper(s));
        }
        if (!wxl.isEmpty()) {
            d.add(upper(wxl));
        }
        for (String s : d) {
            t(c, s, 910, y, 36, MONO, fg, R);
            y += 40;
        }
        float cw = (888f) / 4f;
        for (int i = 0; i < na(); i++) {
            float x = 36 + (i % 4) * cw;
            float t = 214 + (i / 4) * 56;
            float wd = 0;
            if (cur(i)) {
                p.clearShadowLayer();
                String n = String.valueOf(i + 1);
                float bw = tw(n, MONO, 36) + 14;
                fill(c, x, t + 2, x + bw, t + 46, fg);
                tc(c, n, x + bw / 2f, t + 24, 36, MONO, 0xFF000000, C);
                p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
                wd = bw + 10;
            } else {
                wd = t(c, "[" + (i + 1) + "]", x, t + 8, 34, MONO, fg, L) + 10;
            }
            t(c, fit(apps.get(i), cw - wd - 10, MONO, 34), x + wd, t + 8, 34, MONO, fg, L);
            hit(i, x, t, x + cw - 8, t + 50);
        }
        if (!news.isEmpty() || !tk.isEmpty()) {
            p.clearShadowLayer();
            dash(c, 36, 336, 924, 336, 2, 0xFF888888, 8, 6);
            p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
            float ty = 350;
            if (!news.isEmpty()) {
                ty = para(c, "> " + srcU() + " : " + news.get(0), 36, ty, 880, 27, 1.15f, MONO, fg, 2) + 4;
            }
            float end = 36;
            if (!tk.isEmpty()) {
                String s = fit("> " + tkJoin("  "), 860, MONO, 27);
                end = 36 + t(c, s, 36, ty, 27, MONO, fg, L);
            } else {
                ty -= 31;
                end = 36 + tw(fit("> " + srcU() + " : " + news.get(0), 880, MONO, 27), MONO, 27);
            }
            if (blink()) {
                fill(c, end + 10, ty + 2, end + 26, ty + 28, fg);
            }
        }
        p.clearShadowLayer();
        // lignes de balayage + vignettage
        p.setColor(0x57000000);
        for (int yy = 0; yy < 540; yy += 5) {
            c.drawRect(0, yy, 960, yy + 2, p);
        }
        p.setShader(new RadialGradient(480, 270, 560, new int[] {0x00000000, 0x00000000, 0xD9000000}, new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 960, 540, p);
        p.setShader(null);
    }

    // ------------------------------------------------------------------ 10 OSCILLOSCOPE

    private void d10(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        float x0 = 24;
        float y0 = 24;
        float w = 650;
        float h = 380;
        for (int i = 0; i <= 10; i++) {
            if (i == 5) {
                line(c, x0 + i * 65, y0, x0 + i * 65, y0 + h, 1, 0xFF666666);
            } else {
                dash(c, x0 + i * 65, y0, x0 + i * 65, y0 + h, 1, 0xFF2A2A2A, 2, 4);
            }
        }
        for (int j = 0; j <= 8; j++) {
            if (j == 4) {
                line(c, x0, y0 + j * 47.5f, x0 + w, y0 + j * 47.5f, 1, 0xFF666666);
            } else {
                dash(c, x0, y0 + j * 47.5f, x0 + w, y0 + j * 47.5f, 1, 0xFF2A2A2A, 2, 4);
            }
        }
        box(c, x0, y0, x0 + w, y0 + h, 2, wh);
        int[] colors = {0xFFFFFFFF, 0xFFBBBBBB, 0xFF888888};
        float[] widths = {1.8f, 1.2f, 1.2f};
        float ph = secs() * 0.8f;
        int n3 = Math.min(3, tk.size());
        c.save();
        c.clipRect(x0, y0, x0 + w, y0 + h);
        for (int i = 0; i < n3; i++) {
            double s = tk.get(i).c + ph;
            path.reset();
            for (int j = 0; j <= 130; j++) {
                double f;
                if (i == 0) {
                    f = 70 + Math.sin(j / 9.0 + s) * 30 + Math.sin(j * 1.3) * 5 + j * 0.3;
                } else if (i == 1) {
                    f = 10 + Math.sin(j / 5.0 + 2 + s) * 40 + Math.sin(j * 2.1) * 6;
                } else {
                    f = -60 + Math.cos(j / 12.0 + s) * 35 + Math.sin(j * 1.7) * 4;
                }
                float px = x0 + j * 5;
                float py = (float) (y0 + h / 2 - f);
                if (j == 0) {
                    path.moveTo(px, py);
                } else {
                    path.lineTo(px, py);
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(widths[i]);
            p.setColor(col(colors[i]));
            if (i == 1) {
                p.setPathEffect(new DashPathEffect(new float[] {6, 3}, 0));
            } else if (i == 2) {
                p.setPathEffect(new DashPathEffect(new float[] {2, 3}, 0));
            }
            c.drawPath(path, p);
            p.setPathEffect(null);
            p.setStyle(Paint.Style.FILL);
        }
        c.restore();
        for (int i = 0; i < n3; i++) {
            t(c, "CH" + (i + 1) + " " + tk.get(i).line(), 34, 34 + i * 20, 15, MONO, colors[i], L);
        }
        if (n3 == 0) {
            t(c, "NO SIGNAL — BOURSE DESACTIVEE", 34, 34, 15, MONO, wh, L);
        }
        // panneau de droite
        float l = 676;
        float r = 946;
        box(c, l, 14, r, 104, 2, wh);
        clock(c, (l + r) / 2f, 22, clk.length() > 4 ? 70 : 80, MONO, wh, C, 0.02f);
        t(c, fit(upper(date) + (wxl.isEmpty() ? "" : " · " + wxl), 266, MONO, 16), (l + r) / 2f, 110, 16, MONO, wh, C);
        for (int i = 0; i < na(); i++) {
            float t = 136 + i * 48;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, r, t + 41, wh);
            }
            box(c, l, t, r, t + 41, 2, wh);
            tc(c, fit(apps.get(i), 200, on ? MONOB : MONO, 24), l + 10, t + 20.5f, 24, on ? MONOB : MONO, on ? k : wh, L);
            tc(c, "F" + (i + 1), r - 10, t + 20.5f, 24, MONO, on ? k : wh, R);
            hit(i, l, t, r, t + 41);
        }
        if (!news.isEmpty()) {
            box(c, 24, 496, 674, 528, 1, wh);
            StringBuilder sb = new StringBuilder(srcU() + " > ");
            for (String s : news) {
                sb.append(s).append("  >  ");
            }
            marquee(c, sb.toString(), 26, 498, 672, 526, 18, MONO, wh);
        }
    }

    // ------------------------------------------------------------------ 11 BUREAU 1-BIT 1984

    private void d11(Canvas c) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        int key = col(k) ^ (col(wh) * 31);
        if (checker == null || checkerKey != key) {
            Bitmap bm = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    bm.setPixel(x, y, ((x / 2 + y / 2) % 2 == 0) ? col(k) : col(wh));
                }
            }
            checker = new BitmapShader(bm, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            checkerKey = key;
        }
        p.setShader(checker);
        c.drawRect(0, 0, 960, 540, p);
        p.setShader(null);
        // barre de menus
        fill(c, 0, 0, 960, 30, wh);
        fill(c, 0, 30, 960, 33, k);
        fill(c, 16, 8, 30, 22, k);
        float x = 46;
        for (String m : new String[] {"File", "Edit", "View", "Special"}) {
            x += tc(c, m, x, 15, 22, MONOB, k, L) + 22;
        }
        tc(c, dshort + " · " + clockFull(), 944, 15, 22, MONOB, k, R);
        // icônes
        for (int i = 0; i < na(); i++) {
            float l = 24 + (i % 4) * 138;
            float t = 54 + (i / 4) * 138;
            boolean on = cur(i);
            float il = l + 20;
            fill(c, il + 3, t + 3, il + 87, t + 75, k);
            fill(c, il, t, il + 84, t + 72, on ? k : wh);
            box(c, il, t, il + 84, t + 72, 3, k);
            tc(c, glyph(i), il + 42, t + 36, 40, MONOB, on ? wh : k, C);
            String nm = apps.get(i).length() > 9 ? apps.get(i).substring(0, 8) + "." : apps.get(i);
            float nw = tw(nm, MONO, 18) + 10;
            fill(c, l + 62 - nw / 2f, t + 78, l + 62 + nw / 2f, t + 100, on ? k : wh);
            tc(c, nm, l + 62, t + 89, 18, MONO, on ? wh : k, C);
            hit(i, l, t, l + 124, t + 102);
        }
        // fenêtres
        float wy = macWindow(c, 600, 50, 930, 192, "Horloge");
        float cwid = 0;
        String full = clk;
        for (int i = 0; i < full.length(); i++) {
            cwid += full.charAt(i) == ':' ? 2.5f * 10 : 6 * 10;
        }
        pixel(c, clk, 765 - (cwid - 10) / 2f, wy + 10, 10, k);
        t(c, fit(date + (wxl.isEmpty() ? "" : " · " + wxl), 310, MONO, 18), 765, wy + 90, 18, MONO, k, C);
        if (!news.isEmpty()) {
            float ny = macWindow(c, 600, 204, 930, 418, src);
            for (String s : news) {
                ny = para(c, "• " + s, 610, ny + 4, 310, 17, 1.2f, MONO, k, 3);
            }
        }
        if (!tk.isEmpty()) {
            float ty = macWindow(c, 24, 430, 930, 492, "Cours");
            marquee(c, tkJoin("   ·   ") + "   ·   ", 27, ty, 927, 489, 22, MONOB, k);
        }
    }

    /** Fenêtre « Macintosh » : barre de titre rayée, ombre dure. Renvoie le haut du contenu. */
    private float macWindow(Canvas c, float l, float t, float r, float b, String title) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        fill(c, l + 4, t + 4, r + 4, b + 4, k);
        fill(c, l, t, r, b, wh);
        box(c, l, t, r, b, 3, k);
        for (float y = t + 5; y < t + 26; y += 4) {
            fill(c, l + 3, y, r - 3, y + 2, k);
        }
        fill(c, l, t + 26, r, t + 29, k);
        float tw0 = tw(title, MONOB, 18) + 20;
        float cx = (l + r) / 2f;
        fill(c, cx - tw0 / 2f, t + 3, cx + tw0 / 2f, t + 26, wh);
        tc(c, title, cx, t + 15, 18, MONOB, k, C);
        return t + 32;
    }

    // ------------------------------------------------------------------ 12 MENU RPG

    private void d12(Canvas c) {
        int wh = 0xFFFFFFFF;
        int gray = 0xFF8C8C8C;
        rpgBox(c, 12, 12, 668, 162, "TIME");
        float cw = 0;
        for (int i = 0; i < clk.length(); i++) {
            cw += clk.charAt(i) == ':' ? 25 : 60;
        }
        pixel(c, clk, 34, 62, 10, wh);
        if (!sub.isEmpty()) {
            t(c, sub.trim(), 34 + cw + 6, 62, 22, MONOB, wh, L);
        }
        rpgBox(c, 678, 12, 948, 412, "GOLD");
        float y = 48;
        if (tk.isEmpty()) {
            t(c, "HORS LIGNE", 700, y, 22, MONOB, wh, L);
            y += 34;
        }
        for (Tick k : tk) {
            t(c, k.s, 700, y, 22, MONOB, wh, L);
            t(c, k.p, 926, y, 22, MONOB, wh, R);
            y += 34;
        }
        para(c, upper(dshort) + (wxl.isEmpty() ? "" : " · " + wxl), 700, y + 6, 226, 16, 1.2f, MONO, gray, 2);
        rpgBox(c, 12, 172, 668, 412, "COMMANDES");
        float gw = (620 - 24) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 30 + (i % 4) * (gw + 8);
            float t = 212 + (i / 4) * 86;
            if (cur(i)) {
                tri(c, l, t + 18, 16, true, wh);
            }
            tc(c, fit(apps.get(i), gw - 26, MONOB, 23), l + 24, t + 26, 23, MONOB, wh, L);
            hit(i, l, t, l + gw, t + 52);
        }
        rpgBox(c, 12, 422, 948, 528, null);
        if (!news.isEmpty()) {
            float wsrc = t(c, srcU() + " > ", 34, 440, 24, MONOB, gray, L);
            List<String> lines = wrap(news.get(0), 880 - wsrc, MONOB, 24, 1);
            String first = lines.isEmpty() ? "" : lines.get(0);
            t(c, first, 34 + wsrc, 440, 24, MONOB, wh, L);
            String rest = news.get(0).length() > first.replace("…", "").length() ? news.get(0).substring(Math.min(news.get(0).length(), first.replace("…", "").length())).trim() : "";
            if (first.endsWith("…")) {
                rest = "";
            }
            if (!rest.isEmpty()) {
                t(c, fit(rest, 860, MONOB, 24), 34, 472, 24, MONOB, wh, L);
            }
        } else {
            t(c, "Rien a signaler.", 34, 440, 24, MONOB, gray, L);
        }
        if (blink()) {
            tri(c, 912, 496, 16, false, wh);
        }
    }

    private void rpgBox(Canvas c, float l, float t, float r, float b, String title) {
        fill(c, l, t, r, b, 0xFF000000);
        box(c, l, t, r, b, 2, 0xFFFFFFFF);
        box(c, l + 4, t + 4, r - 4, b - 4, 2, 0xFFFFFFFF);
        if (title != null) {
            t(c, title, l + 22, t + 14, 16, MONO, 0xFF8C8C8C, L, 0.2f);
        }
    }

    // ------------------------------------------------------------------ 13 HUD SCI-FI

    private void d13(Canvas c) {
        int wh = 0xFFFFFFFF;
        int gray = 0xFF8C8C8C;
        hudPanel(c, 14, 14, 334, 344, "HEURE LOCALE");
        float cx = 174;
        float cy = 190;
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6);
            float r1 = 142;
            float r2 = i % 5 != 0 ? 148 : 156;
            line(c, cx + r1 * (float) Math.sin(a), cy - r1 * (float) Math.cos(a), cx + r2 * (float) Math.sin(a), cy - r2 * (float) Math.cos(a),
                1, i % 5 != 0 ? 0xFF555555 : wh);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(col(0xFF333333));
        c.drawCircle(cx, cy, 118, p);
        p.setStrokeWidth(6);
        p.setColor(col(wh));
        rf.set(cx - 118, cy - 118, cx + 118, cy + 118);
        c.drawArc(rf, -90, 360f * Math.max(1, minute) / 60f, false, p);
        p.setStyle(Paint.Style.FILL);
        t(c, clk, cx, cy - 34, clk.length() > 4 ? 54 : 62, MONO, wh, C);
        t(c, sub.trim(), cx, cy + 26, 18, MONO, gray, C);
        t(c, fit(upper(date), 200, MONO, 16), cx, cy + 50, 16, MONO, gray, C);
        // favoris
        float gw = (596 - 36) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 350 + (i % 4) * (gw + 12);
            float t = 14 + (i / 4) * 137;
            float b = t + 125;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, b, 0x24FFFFFF);
                box(c, l - 5, t - 5, l + gw + 5, b + 5, 1, wh);
            }
            box(c, l, t, l + gw, b, 1, on ? wh : 0xFF555555);
            t(c, glyph(i), l + gw / 2f, t + 26, 42, MONO, wh, C);
            t(c, fit(apps.get(i), gw - 16, MONO, 20), l + gw / 2f, t + 82, 20, MONO, wh, C);
            hit(i, l, t, l + gw, b);
        }
        if (!news.isEmpty()) {
            hudPanel(c, 350, 290, 946, 420, "FEED // " + srcU());
            float y = 322;
            for (int i = 0; i < news.size(); i++) {
                t(c, fit((i == 0 ? "> " : "· ") + news.get(i), 570, MONO, 18), 362, y, 18, MONO, wh, L);
                y += 26;
            }
        }
        hudPanel(c, 14, 358, 334, 526, "CONDITIONS");
        String[] cond = {wxl.isEmpty() ? "METEO OFF" : upper(wxl), net, (news.isEmpty() ? "FLUX OFF" : "FLUX ACTIF") + " · " + (tk.isEmpty() ? "COURS OFF" : "COURS ACTIFS")};
        for (int i = 0; i < cond.length; i++) {
            t(c, fit(cond[i], 296, MONO, 18), 26, 390 + i * 28, 18, MONO, gray, L);
        }
        if (!tk.isEmpty()) {
            hudPanel(c, 350, 434, 946, 526, "MARCHES");
            float slot = 576f / 3f;
            for (int i = 0; i < Math.min(6, tk.size()); i++) {
                t(c, fit(tk.get(i).line(), slot - 8, MONO, 16), 362 + (i % 3) * slot, 466 + (i / 3) * 24, 16, MONO, wh, L);
            }
        }
    }

    private void hudPanel(Canvas c, float l, float t, float r, float b, String title) {
        int wh = 0xFFFFFFFF;
        box(c, l, t, r, b, 1, 0xFF2C2C2C);
        float k = 16;
        fill(c, l, t, l + k, t + 2, wh);
        fill(c, l, t, l + 2, t + k, wh);
        fill(c, r - k, t, r, t + 2, wh);
        fill(c, r - 2, t, r, t + k, wh);
        fill(c, l, b - 2, l + k, b, wh);
        fill(c, l, b - k, l + 2, b, wh);
        fill(c, r - k, b - 2, r, b, wh);
        fill(c, r - 2, b - k, r, b, wh);
        t(c, title, l + 12, t + 10, 13, MONO, 0xFF8C8C8C, L, 0.3f);
    }

    // ------------------------------------------------------------------ 14 TABLEUR

    private void d14(Canvas c) {
        int k = 0xFF000000;
        int grid = 0xFFD4D4D4;
        int head = 0xFFF0F0F0;
        int gray = 0xFF555555;
        fill(c, 0, 0, 960, 28, 0xFFF3F3F3);
        line(c, 0, 28, 960, 28, 1, 0xFFC6C6C6);
        float x = 12;
        x += tc(c, "FREE_TV.xlsx", x, 14, 16, SANSB, k, L) + 22;
        for (String m : new String[] {"Fichier", "Accueil", "Donnees"}) {
            x += tc(c, m, x, 14, 16, SANS, k, L) + 22;
        }
        line(c, 0, 56, 960, 56, 1, 0xFFC6C6C6);
        tc(c, "A1", 12, 42, 17, SANS, k, L);
        line(c, 46, 28, 46, 56, 1, 0xFFC6C6C6);
        tc(c, "fx", 58, 42, 17, SANS, k, L);
        line(c, 86, 28, 86, 56, 1, 0xFFC6C6C6);
        tc(c, "=MAINTENANT()", 98, 42, 17, MONO, k, L);

        float cw = (960 - 34) / 8f;
        float[] rows = {56, 78, 124, 170, 234, 298, 330, 360, 390, 420, 450};
        // en-têtes
        fill(c, 0, 56, 960, 78, head);
        for (int i = 0; i < 8; i++) {
            tc(c, String.valueOf((char) ('A' + i)), 34 + i * cw + cw / 2f, 67, 15, SANS, gray, C);
        }
        int lastRow = 4 + (news.isEmpty() ? 0 : 1) + Math.min(4, tk.size());
        float bottom = rows[Math.min(rows.length - 1, lastRow + 1)];
        fill(c, 0, 78, 34, bottom, head);
        for (int r = 1; r <= lastRow; r++) {
            tc(c, String.valueOf(r), 17, (rows[r] + rows[r + 1]) / 2f, 15, SANS, gray, C);
        }
        for (int i = 0; i <= 8; i++) {
            line(c, 34 + i * cw, 56, 34 + i * cw, bottom, 1, grid);
        }
        for (float y : rows) {
            if (y <= bottom) {
                line(c, 0, y, 960, y, 1, grid);
            }
        }
        line(c, 34, 56, 34, bottom, 1, grid);
        // A1:D2 horloge, E1:H1 date, E2:H2 état
        fill(c, 35, 79, 34 + 4 * cw - 1, 169, 0xFFFFFFFF);
        clock(c, 44, 86, 80, SANSB, k, L, 0f);
        fill(c, 34 + 4 * cw + 1, 79, 959, 123, 0xFFFFFFFF);
        tc(c, fit(date, 4 * cw - 20, SANS, 30), 34 + 4 * cw + 10, 101, 30, SANS, k, L);
        fill(c, 34 + 4 * cw + 1, 125, 959, 169, 0xFFFFFFFF);
        tc(c, fit((wxl.isEmpty() ? "" : wxl + " · ") + net, 4 * cw - 20, SANS, 22), 34 + 4 * cw + 10, 147, 22, SANS, gray, L);
        // favoris : lignes 3 et 4, cellules de 2 colonnes
        for (int i = 0; i < na(); i++) {
            float l = 34 + (i % 4) * 2 * cw;
            float t = rows[3 + i / 4];
            float r = l + 2 * cw;
            float b = rows[4 + i / 4];
            fill(c, l + 1, t + 1, r - 1, b - 1, 0xFFFFFFFF);
            t(c, glyph(i) + " · F" + (i + 1), l + 10, t + 8, 14, SANS, 0xFF666666, L);
            t(c, fit(apps.get(i), 2 * cw - 20, SANSB, 28), l + 10, t + 26, 28, SANSB, k, L);
            if (cur(i)) {
                box(c, l, t, r, b, 4, k);
            }
            hit(i, l, t, r, b);
        }
        int row = 5;
        if (!news.isEmpty()) {
            float t = rows[row];
            float wsrc = tc(c, srcU(), 44, t + 16, 18, SANSB, k, L);
            tc(c, fit(" · " + news.get(0), 900 - wsrc, SANS, 18), 44 + wsrc, t + 16, 18, SANS, k, L);
            row++;
        }
        for (int i = 0; i < Math.min(4, tk.size()); i++, row++) {
            Tick tt = tk.get(i);
            float cy = (rows[row] + rows[row + 1]) / 2f;
            tc(c, tt.s, 44, cy, 18, SANSB, k, L);
            tc(c, tt.p, 44 + 2 * cw, cy, 18, SANS, k, L);
            float bw = 40 + (float) Math.min(4, Math.abs(tt.c)) * 40;
            fill(c, 44 + 4 * cw, cy - 7, 44 + 4 * cw + bw, cy + 7, k);
            tc(c, tt.pct(), 44 + 4 * cw + bw + 8, cy, 18, SANS, k, L);
        }
        // onglets
        fill(c, 0, 512, 960, 540, 0xFFF3F3F3);
        line(c, 0, 512, 960, 512, 1, 0xFFC6C6C6);
        float tx = 0;
        String[] tabs = {"Accueil", "Applis", "Infos", "Bourse"};
        for (int i = 0; i < tabs.length; i++) {
            float wdt = tw(tabs[i], i == 0 ? SANSB : SANS, 16) + 28;
            if (i == 0) {
                fill(c, tx, 511, tx + wdt, 540, 0xFFFFFFFF);
                fill(c, tx, 511, tx + wdt, 514, k);
            }
            tc(c, tabs[i], tx + 14, 527, 16, i == 0 ? SANSB : SANS, k, L);
            line(c, tx + wdt, 512, tx + wdt, 540, 1, 0xFFC6C6C6);
            tx += wdt;
        }
    }

    // ------------------------------------------------------------------ 15 UN SEUL PROMPT

    private void d15(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        p.setColor(col(0xFF222222));
        for (int y = 11; y < 540; y += 22) {
            for (int x = 11; x < 960; x += 22) {
                c.drawCircle(x, y, 2, p);
            }
        }
        clock(c, 28, 26, 92, MONOB, wh, L, -0.04f);
        float y = 128;
        String d = date;
        t(c, fit(d, 330, MONO, 24), 30, y, 24, MONO, wh, L);
        y += 30;
        if (!wxl.isEmpty()) {
            t(c, wxl, 30, y, 24, MONO, wh, L);
            y += 30;
        }
        if (!news.isEmpty()) {
            y += 14;
            line(c, 30, y, 360, y, 2, wh);
            y += 8;
            t(c, srcU(), 30, y, 16, MONOB, wh, L);
            y += 22;
            for (String s : news) {
                y = para(c, "> " + s, 30, y, 330, 16, 1.25f, MONO, 0xFFCCCCCC, 3) + 2;
            }
        }
        if (!tk.isEmpty()) {
            y += 8;
            dash(c, 30, y, 360, y, 1, 0xFF666666, 4, 3);
            y += 8;
            for (int i = 0; i < tk.size(); i++) {
                Tick tt = tk.get(i);
                t(c, tt.s + " " + tt.pct(), 30 + (i % 2) * 170, y + (i / 2) * 22, 16, MONO, wh, L);
            }
        }
        float l = 410;
        float r = 930;
        float h = 24 + 58 + 3 + Math.max(1, na()) * 54 + 3;
        fill(c, l + 10, 34, r + 10, 24 + h + 10, 0xFF333333);
        fill(c, l, 24, r, 24 + h, k);
        box(c, l, 24, r, 24 + h, 3, wh);
        float iw = t(c, "›", l + 18, 38, 28, MONO, 0xFF8C8C8C, L);
        float lw = t(c, "lancer…", l + 30 + iw, 38, 28, MONO, wh, L);
        if (blink()) {
            fill(c, l + 36 + iw + lw, 40, l + 52 + iw + lw, 72, wh);
        }
        fill(c, l, 82, r, 85, wh);
        for (int i = 0; i < na(); i++) {
            float t = 85 + i * 54;
            boolean on = cur(i);
            if (on) {
                fill(c, l + 3, t, r - 3, t + 54, wh);
            }
            int fg = on ? k : wh;
            tc(c, fit(apps.get(i), 400, on ? MONOB : MONO, 28), l + 18, t + 27, 28, on ? MONOB : MONO, fg, L);
            String num = String.valueOf(i + 1);
            float nw = tw(num, MONO, 16) + 16;
            box(c, r - 18 - nw, t + 16, r - 18, t + 38, 1, fg);
            tc(c, num, r - 18 - nw / 2f, t + 27, 16, MONO, fg, C);
            hit(i, l, t, r, t + 54);
        }
    }

    // ------------------------------------------------------------------ 16 TABLEAU KANBAN

    private void d16(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        int gray = 0xFF8C8C8C;
        float cwid = clock(c, 18, 14, 80, MONOB, wh, L, 0f);
        t(c, fit(date + (wxl.isEmpty() ? "" : " · " + wxl), 900 - cwid, MONO, 24), 18 + cwid + 20, 56, 24, MONO, wh, L);
        List<float[]> cols = new ArrayList<float[]>();
        float fr = 1.5f + (news.isEmpty() ? 0 : 1f) + (tk.isEmpty() ? 0 : 0.8f);
        int ncol = 1 + (news.isEmpty() ? 0 : 1) + (tk.isEmpty() ? 0 : 1);
        float avail = 924 - (ncol - 1) * 14;
        float x = 18;
        float top = 108;
        float bot = 526;
        float w0 = avail * 1.5f / fr;
        cols.add(new float[] {x, x + w0});
        x += w0 + 14;
        if (!news.isEmpty()) {
            float w1 = avail / fr;
            cols.add(new float[] {x, x + w1});
            x += w1 + 14;
        }
        if (!tk.isEmpty()) {
            cols.add(new float[] {x, x + avail * 0.8f / fr});
        }
        for (float[] col : cols) {
            dashBox(c, col[0], top, col[1], bot, 3, 0xFF555555, 9, 6);
        }
        float[] f = cols.get(0);
        t(c, "FAVORIS", f[0] + 12, top + 12, 14, MONO, gray, L, 0.3f);
        float gw = (f[1] - f[0] - 24 - 8) / 2f;
        for (int i = 0; i < na(); i++) {
            float l = f[0] + 12 + (i % 2) * (gw + 8);
            float t = top + 38 + (i / 2) * 52;
            float r = l + gw;
            float b = t + 42;
            boolean on = cur(i);
            c.save();
            if (on) {
                c.rotate(-2f, (l + r) / 2f, (t + b) / 2f);
                fill(c, l + 8, t + 8, r + 8, b + 8, wh);
            } else {
                fill(c, l + 5, t + 5, r + 5, b + 5, 0xFF333333);
            }
            fill(c, l, t, r, b, on ? wh : k);
            box(c, l, t, r, b, 3, wh);
            float nw = tc(c, String.valueOf(i + 1), l + 12, (t + b) / 2f, 22, MONO, on ? k : wh, L) + 8;
            tc(c, fit(apps.get(i), gw - 24 - nw, MONOB, 22), l + 12 + nw, (t + b) / 2f, 22, MONOB, on ? k : wh, L);
            c.restore();
            hit(i, l, t, r, b);
        }
        int ci = 1;
        if (!news.isEmpty()) {
            float[] n = cols.get(ci++);
            t(c, fit("INFOS · " + srcU(), n[1] - n[0] - 24, MONO, 14), n[0] + 12, top + 12, 14, MONO, gray, L, 0.3f);
            float y = top + 38;
            for (String s : news) {
                List<String> lines = wrap(s, n[1] - n[0] - 44, MONO, 16, 4);
                float h = lines.size() * 19 + 14;
                fill(c, n[0] + 17, y + 5, n[1] - 7, y + h + 5, 0xFF333333);
                fill(c, n[0] + 12, y, n[1] - 12, y + h, k);
                box(c, n[0] + 12, y, n[1] - 12, y + h, 3, wh);
                float ly = y + 8;
                for (String ln : lines) {
                    t(c, ln, n[0] + 22, ly, 16, MONO, wh, L);
                    ly += 19;
                }
                y += h + 10;
            }
        }
        if (!tk.isEmpty()) {
            float[] b = cols.get(ci);
            t(c, "BOURSE", b[0] + 12, top + 12, 14, MONO, gray, L, 0.3f);
            float y = top + 38;
            for (int i = 0; i < Math.min(5, tk.size()); i++) {
                fill(c, b[0] + 17, y + 5, b[1] - 7, y + 41, 0xFF333333);
                fill(c, b[0] + 12, y, b[1] - 12, y + 36, k);
                box(c, b[0] + 12, y, b[1] - 12, y + 36, 3, wh);
                tc(c, tk.get(i).s, b[0] + 22, y + 18, 18, MONO, wh, L);
                tc(c, tk.get(i).p, b[1] - 22, y + 18, 18, MONO, wh, R);
                y += 46;
            }
        }
    }

    // ------------------------------------------------------------------ 17 AFFICHE BAUHAUS

    private void d17(Canvas c) {
        int k = 0xFF000000;
        int paper = 0xFFF4F4F4;
        p.setColor(col(k));
        c.drawCircle(174, 170, 150, p);
        clock(c, 174, 98, clk.length() > 4 ? 100 : 118, COND, paper, C, 0.02f);
        t(c, fit(upper(dshort), 240, COND, 26), 174, 222, 26, COND, paper, C, 0.12f);
        float gw = (586 - 36) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 350 + (i % 4) * (gw + 12);
            float t = 20 + (i / 4) * 146;
            float r = l + gw;
            float b = t + 134;
            boolean on = cur(i);
            int shape = i % 3;
            boolean filled = on || shape == 1;
            p.setColor(col(k));
            if (shape == 0) {
                rf.set(l, t, r, b);
                if (filled) {
                    c.drawOval(rf, p);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(8);
                    rf.set(l + 4, t + 4, r - 4, b - 4);
                    c.drawOval(rf, p);
                    p.setStyle(Paint.Style.FILL);
                }
                t(c, fit(upper(apps.get(i)), gw - 30, COND, 28), (l + r) / 2f, b - 50, 28, COND, filled ? paper : k, C);
                t(c, String.valueOf(i + 1), (l + r) / 2f, t + 18, 34, COND, filled ? paper : k, C);
            } else {
                if (filled) {
                    fill(c, l, t, r, b, k);
                } else {
                    box(c, l, t, r, b, 8, k);
                }
                t(c, String.valueOf(i + 1), r - 12, t + 8, 40, COND, filled ? paper : k, R);
                t(c, fit(upper(apps.get(i)), gw - 24, COND, 30), l + 14, b - 42, 30, COND, filled ? paper : k, L);
            }
            hit(i, l, t, r, b);
        }
        t(c, upper(wxl), 24, 330, 34, COND, k, L, 0.08f);
        if (!news.isEmpty()) {
            c.save();
            c.rotate(-2.5f, 480, 387);
            fill(c, -20, 352, 980, 422, k);
            tc(c, fit(srcU() + " > " + upper(news.get(0)), 880, COND, 30), 40, 387, 30, COND, paper, L);
            c.restore();
        }
        if (!tk.isEmpty()) {
            fill(c, 0, 488, 960, 496, k);
            float slot = 920f / Math.min(5, tk.size());
            for (int i = 0; i < Math.min(5, tk.size()); i++) {
                Tick tt = tk.get(i);
                tc(c, tt.s + " " + tt.p + " " + (tt.c >= 0 ? "+" : "-"), 20 + i * slot, 518, 26, COND, k, L);
            }
        }
    }

    // ------------------------------------------------------------------ 18 DOSSIER CLASSIFIE

    private void d18(Canvas c) {
        int ink = 0xFF111111;
        int paper = 0xFFF6F6F4;
        fill(c, 32, 24, 940, 528, 0xFF888888);
        fill(c, 26, 18, 934, 522, paper);
        float bw = tw("DOSSIER DU JOUR", TYPE, 32) + 28;
        box(c, 50, 34, 50 + bw, 80, 4, ink);
        tc(c, "DOSSIER DU JOUR", 64, 57, 32, TYPE, ink, L);
        clock(c, 50 + bw + (610 - bw) / 2f + 40, 26, 60, TYPE, ink, C, 0f);
        t(c, fit(upper(date), 220, TYPE, 16), 910, 38, 16, TYPE, ink, R);
        t(c, wxl.isEmpty() ? "" : fit("LIEU : " + upper(wxl), 220, TYPE, 16), 910, 60, 16, TYPE, ink, R);
        fill(c, 50, 96, 910, 99, ink);
        float gw = (860 - 30) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 50 + (i % 4) * (gw + 10);
            float t = 112 + (i / 4) * 80;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, t + 70, ink);
            }
            box(c, l, t, l + gw, t + 70, 3, ink);
            t(c, "N°" + (i + 1), l + gw - 8, t + 6, 14, TYPE, on ? paper : ink, R);
            tc(c, fit(apps.get(i), gw - 20, TYPE, 25), l + 10, t + 42, 25, TYPE, on ? paper : ink, L);
            hit(i, l, t, l + gw, t + 70);
        }
        float y = 280;
        if (!news.isEmpty()) {
            t(c, "EXTRAITS (" + srcU() + ")", 50, y, 17, MONOB, ink, L);
            y += 26;
            for (String s : news) {
                String[] w = s.split(" ");
                float x = 50;
                x += t(c, "> ", x, y, 17, TYPE, ink, L);
                int line = 0;
                for (int i = 0; i < w.length && line < 2; i++) {
                    float ww = tw(w[i] + " ", TYPE, 17);
                    if (x + ww > 540) {
                        line++;
                        if (line >= 2) {
                            break;
                        }
                        x = 68;
                        y += 21;
                    }
                    if (i == 2) {
                        fill(c, x, y + 1, x + ww - 6, y + 19, ink);
                    } else {
                        t(c, w[i], x, y, 17, TYPE, ink, L);
                    }
                    x += ww;
                }
                y += 29;
            }
        }
        if (!tk.isEmpty()) {
            float x = 560;
            float yy = 280;
            t(c, "SURVEILLANCE", x, yy, 17, MONOB, ink, L);
            yy += 26;
            for (int i = 0; i < Math.min(5, tk.size()); i++) {
                Tick tt = tk.get(i);
                t(c, tt.s, x, yy, 17, TYPE, ink, L);
                t(c, tt.p + " " + (tt.c >= 0 ? "+" : "-"), 910, yy, 17, TYPE, ink, R);
                line(c, x, yy + 22, 910, yy + 22, 1, ink);
                yy += 28;
            }
        }
        c.save();
        c.rotate(-7f, 820, 486);
        String st = "VU " + clk;
        float sw = tw(st, TYPE, 26) + 24;
        p.setAlpha(217);
        box(c, 820 - sw / 2f, 466, 820 + sw / 2f, 506, 4, 0xD9111111);
        tc(c, st, 820, 486, 26, TYPE, 0xD9111111, C);
        c.restore();
    }

    // ------------------------------------------------------------------ 19 TABLEAU DES DEPARTS

    private void d19(Canvas c) {
        float x = 22;
        for (int i = 0; i < clk.length(); i++) {
            char ch = clk.charAt(i);
            if (ch == ':') {
                tc(c, ":", x + 20, 76, 100, MONOB, 0xFFF0F0F0, C);
                x += 46;
            } else {
                flap(c, String.valueOf(ch), x, 16, 78, 120, 100, false, false, 1f);
                x += 84;
            }
        }
        float dx = x + 24;
        String l1 = dl.length > 0 ? dl[0] : "";
        String l2 = (dl.length > 1 ? dl[1] : "") + (sub.isEmpty() ? "" : " " + sub.trim());
        flapRow(c, l1, dx, 36, 10, false, false, 1f);
        flapRow(c, l2, dx, 80, 14, false, false, 1f);
        t(c, "FAVORIS", 22, 150, 14, MONO, 0xFF8C8C8C, L, 0.3f);
        float colW = (916 - 20) / 2f;
        // retournement périodique (toutes les 6 s), à la manière d'un vrai tableau
        float cyc = (secs() % 6f) / 6f;
        float flip = cyc > 0.92f ? Math.abs((float) Math.cos((cyc - 0.92f) / 0.08f * Math.PI)) : 1f;
        for (int i = 0; i < na(); i++) {
            float l = 22 + (i % 2) * (colW + 20);
            float t = 172 + (i / 2) * 40;
            flapRow(c, (i + 1) + " " + apps.get(i), l, t, 14, cur(i), false, flip);
            hit(i, l, t, l + 14 * 27, t + 34);
        }
        float y = 172 + 4 * 40 + 6;
        if (!news.isEmpty()) {
            t(c, srcU(), 22, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            flapRow(c, news.get(0), 22, y + 20, 33, false, false, 1f);
            y += 66;
        }
        if (!tk.isEmpty()) {
            t(c, "BOURSE", 22, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(3, tk.size()); i++) {
                sb.append(i > 0 ? "  " : "").append(tk.get(i).s).append(' ').append(tk.get(i).p);
            }
            flapRow(c, sb.toString(), 22, y + 20, 33, false, true, 1f);
        }
    }

    private void flapRow(Canvas c, String s, float x, float top, int n, boolean inverted, boolean dim, float sy) {
        String u = upper(s);
        for (int i = 0; i < n; i++) {
            String ch = i < u.length() ? String.valueOf(u.charAt(i)) : " ";
            flap(c, ch, x + i * 27, top, 22, 34, 25, inverted, dim, sy);
        }
    }

    private void flap(Canvas c, String ch, float l, float t, float w, float h, float size, boolean inverted, boolean dim, float sy) {
        c.save();
        c.scale(1f, Math.max(0.05f, sy), l + w / 2f, t + h / 2f);
        fill(c, l, t, l + w, t + h * 0.49f, inverted ? 0xFFF0F0F0 : 0xFF222222);
        fill(c, l, t + h * 0.51f, l + w, t + h, inverted ? 0xFFE0E0E0 : 0xFF161616);
        fill(c, l, t + h * 0.49f, l + w, t + h * 0.51f, inverted ? 0xFFAAAAAA : 0xFF000000);
        tc(c, ch, l + w / 2f, t + h / 2f, size, MONOB, inverted ? 0xFF000000 : dim ? 0xFF666666 : 0xFFF0F0F0, C);
        c.restore();
    }

    // ------------------------------------------------------------------ 20 RADAR-HORLOGE

    private void d20(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        float cx = 270;
        float cy = 270;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(col(0xFF444444));
        c.drawCircle(cx, cy, 210, p);
        c.drawCircle(cx, cy, 150, p);
        c.drawCircle(cx, cy, 90, p);
        p.setStrokeWidth(2);
        p.setColor(col(wh));
        p.setPathEffect(new DashPathEffect(new float[] {1, 6.9f}, 0));
        c.drawCircle(cx, cy, 210, p);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        // balayage
        float a = anim ? (secs() % 8f) / 8f * 360f : 300f;
        int w0 = col(0x00FFFFFF);
        SweepGradient sg = new SweepGradient(cx, cy, new int[] {w0, w0, col(0x26FFFFFF), col(0x73FFFFFF)}, new float[] {0f, 0.83f, 0.997f, 1f});
        Matrix m = new Matrix();
        m.setRotate(a - 90f, cx, cy);
        sg.setLocalMatrix(m);
        p.setShader(sg);
        c.drawCircle(cx, cy, 205, p);
        p.setShader(null);
        // applis autour du cadran
        int n = na();
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(i * 360.0 / Math.max(1, n));
            float x = cx + 205 * (float) Math.sin(ang);
            float y = cy - 205 * (float) Math.cos(ang);
            float l = x - 75;
            float t = y - 24;
            boolean on = cur(i);
            fill(c, l, t, l + 150, t + 48, on ? wh : k);
            box(c, l, t, l + 150, t + 48, 2, wh);
            tc(c, fit(apps.get(i), 136, on ? MONOB : MONO, 22), x, y, 22, on ? MONOB : MONO, on ? k : wh, C);
            hit(i, l, t, l + 150, t + 48);
        }
        clock(c, cx, cy - 60, clk.length() > 4 ? 84 : 96, MONO, wh, C, 0f);
        t(c, fit(upper(date), 230, MONO, 18), cx, cy + 40, 18, MONO, wh, C);
        t(c, upper(wxl), cx, cy + 64, 18, MONO, wh, C);
        // panneau de droite
        float l = 545;
        float r = 940;
        float y = 20;
        if (!news.isEmpty()) {
            t(c, srcU(), l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            y += 30;
            for (String s : news) {
                y = para(c, "> " + s, l, y, r - l, 18, 1.2f, MONO, wh, 3) + 6;
            }
            y += 6;
        }
        if (!tk.isEmpty()) {
            t(c, "MARCHES", l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            y += 30;
            for (Tick tt : tk) {
                t(c, tt.s, l, y, 20, MONO, wh, L);
                t(c, tt.p + " " + tt.pct(), r, y, 20, MONO, wh, R);
                y += 28;
            }
        }
        if (news.isEmpty() && tk.isEmpty()) {
            t(c, "HORS LIGNE", l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            t(c, "Heure et favoris seulement.", l, y + 30, 18, MONO, wh, L);
        }
    }
}
