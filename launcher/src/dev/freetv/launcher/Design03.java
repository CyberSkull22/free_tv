package dev.freetv.launcher;

import android.graphics.Canvas;

/** Accueil n° 3 : GAZETTE. */
final class Design03 extends Design {

    @Override
    void draw(Canvas c) {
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
}
