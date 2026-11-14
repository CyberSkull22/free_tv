package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;

/** Accueil n° 10 : OSCILLOSCOPE. */
final class Design10 extends Design {

    @Override
    void draw(Canvas c) {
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
}
