package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Accueil n° 6 : BLUEPRINT. */
final class Design06 extends Design {

    @Override
    void draw(Canvas c) {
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
}
