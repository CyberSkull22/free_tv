package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 7 : TICKET DE CAISSE. */
final class Design07 extends Design {

    @Override
    void draw(Canvas c) {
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
}
