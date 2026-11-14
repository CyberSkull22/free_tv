package dev.freetv.launcher;

import android.graphics.Canvas;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 15 : UN SEUL PROMPT. */
final class Design15 extends Design {

    @Override
    void draw(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        p.setColor(col(0xFF222222));
        for (int y = 11; y < 540; y += 22) {
            for (int x = 11; x < 960; x += 22) {
                c.drawCircle(x, y, 2, p);
            }
        }
        clock(c, 28, 26, 92, MONOB, wh, L, -0.04f);
        float y = 128;
        String d = date;
        t(c, fit(d, 330, MONO, 24), 30, y, 24, MONO, wh, L);
        y += 30;
        if (!wxl.isEmpty()) {
            t(c, wxl, 30, y, 24, MONO, wh, L);
            y += 30;
        }
        if (!news.isEmpty()) {
            y += 14;
            line(c, 30, y, 360, y, 2, wh);
            y += 8;
            t(c, srcU(), 30, y, 16, MONOB, wh, L);
            y += 22;
            for (String s : news) {
                y = para(c, "> " + s, 30, y, 330, 16, 1.25f, MONO, 0xFFCCCCCC, 3) + 2;
            }
        }
        if (!tk.isEmpty()) {
            y += 8;
            dash(c, 30, y, 360, y, 1, 0xFF666666, 4, 3);
            y += 8;
            for (int i = 0; i < tk.size(); i++) {
                Tick tt = tk.get(i);
                t(c, tt.s + " " + tt.pct(), 30 + (i % 2) * 170, y + (i / 2) * 22, 16, MONO, wh, L);
            }
        }
        float l = 410;
        float r = 930;
        float h = 24 + 58 + 3 + Math.max(1, na()) * 54 + 3;
        fill(c, l + 10, 34, r + 10, 24 + h + 10, 0xFF333333);
        fill(c, l, 24, r, 24 + h, k);
        box(c, l, 24, r, 24 + h, 3, wh);
        float iw = t(c, "›", l + 18, 38, 28, MONO, 0xFF8C8C8C, L);
        float lw = t(c, "lancer…", l + 30 + iw, 38, 28, MONO, wh, L);
        if (blink()) {
            fill(c, l + 36 + iw + lw, 40, l + 52 + iw + lw, 72, wh);
        }
        fill(c, l, 82, r, 85, wh);
        for (int i = 0; i < na(); i++) {
            float t = 85 + i * 54;
            boolean on = cur(i);
            if (on) {
                fill(c, l + 3, t, r - 3, t + 54, wh);
            }
            int fg = on ? k : wh;
            tc(c, fit(apps.get(i), 400, on ? MONOB : MONO, 28), l + 18, t + 27, 28, on ? MONOB : MONO, fg, L);
            String num = String.valueOf(i + 1);
            float nw = tw(num, MONO, 16) + 16;
            box(c, r - 18 - nw, t + 16, r - 18, t + 38, 1, fg);
            tc(c, num, r - 18 - nw / 2f, t + 27, 16, MONO, fg, C);
            hit(i, l, t, r, t + 54);
        }
    }
}
