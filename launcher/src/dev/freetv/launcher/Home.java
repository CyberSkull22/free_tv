package dev.freetv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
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
 * dernière ligne mène à la liste complète des applis, placée sous l'écran ; Haut depuis la première
 * ligne ouvre INFOS ET BOURSE (articles et données de marché) quand des titres ou des cours sont affichés.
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
        /** Haut depuis la ligne du haut, quand des titres ou des cours sont affichés. */
        void onFeeds();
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

    private final Design[] designs = new Design[COUNT];
    private final List<RectF> hits = new ArrayList<RectF>();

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

    boolean hasFeeds() {
        return !news.isEmpty() || !tk.isEmpty();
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
            if (dy < 0 && listener != null && hasFeeds()) {
                listener.onFeeds();
                return true;
            }
            return dy < 0 || dx != 0; // rien à choisir : Bas mène à la liste
        }
        int next;
        if (design == 19 && dx != 0) {
            next = (sel + dx + n) % n; // radar : gauche / droite tournent autour du cadran
        } else {
            next = nearest(n, dx, dy);
        }
        if (next < 0) {
            if (dy < 0 && listener != null && hasFeeds()) {
                listener.onFeeds(); // Haut sans voisin : infos et bourse (articles, données de marché)
                return true;
            }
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

    // ------------------------------------------------------------------ dessin

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w / 960f, h / 540f);
        hits.clear();
        Design d = current();
        c.drawColor(d.col(bgOf()));
        c.save();
        c.translate((w - 960f * s) / 2f, (h - 540f * s) / 2f);
        c.scale(s, s);
        c.clipRect(0, 0, 960, 540);
        d.draw(c);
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

    /** Design affiché, créé à la demande, avec le modèle à jour. */
    private Design current() {
        Design d = designs[design];
        if (d == null) {
            d = designs[design] = create(design);
        }
        d.clk = clk;
        d.sub = sub;
        d.dl = dl;
        d.date = date;
        d.dshort = dshort;
        d.wxl = wxl;
        d.net = net;
        d.src = src;
        d.apps = apps;
        d.news = news;
        d.tk = tk;
        d.minute = minute;
        d.sel = sel;
        d.focused = isFocused();
        d.inv = inv;
        d.oled = oled;
        d.anim = anim;
        d.speed = speed;
        d.t0 = t0;
        d.hits = hits;
        d.p.reset();
        d.p.setAntiAlias(true);
        return d;
    }

    private static Design create(int i) {
        switch (i) {
            case 0: return new Design01();
            case 1: return new Design02();
            case 2: return new Design03();
            case 3: return new Design04();
            case 4: return new Design05();
            case 5: return new Design06();
            case 6: return new Design07();
            case 7: return new Design08();
            case 8: return new Design09();
            case 9: return new Design10();
            case 10: return new Design11();
            case 11: return new Design12();
            case 12: return new Design13();
            case 13: return new Design14();
            case 14: return new Design15();
            case 15: return new Design16();
            case 16: return new Design17();
            case 17: return new Design18();
            case 18: return new Design19();
            case 19: return new Design20();
            default: throw new IllegalArgumentException("design " + i);
        }
    }
}
