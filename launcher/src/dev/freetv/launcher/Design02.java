package dev.freetv.launcher;

import android.graphics.Canvas;

/** Accueil n° 2 : FLIPPER 1-BIT. */
final class Design02 extends Design {

    @Override
    void draw(Canvas c) {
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
}
