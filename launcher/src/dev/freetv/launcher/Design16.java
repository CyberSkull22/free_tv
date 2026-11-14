package dev.freetv.launcher;

import android.graphics.Canvas;

import java.util.ArrayList;
import java.util.List;

/** Accueil n° 16 : TABLEAU KANBAN. */
final class Design16 extends Design {

    @Override
    void draw(Canvas c) {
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
}
