package dev.freetv.launcher;

import android.graphics.Canvas;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 18 : DOSSIER CLASSIFIE. */
final class Design18 extends Design {

    @Override
    void draw(Canvas c) {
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
}
