package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 17 : AFFICHE BAUHAUS. */
final class Design17 extends Design {

    @Override
    void draw(Canvas c) {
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
}
