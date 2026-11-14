package dev.freetv.launcher;

import android.graphics.Canvas;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 4 : SWISS POSTER. */
final class Design04 extends Design {

    @Override
    void draw(Canvas c) {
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
}
