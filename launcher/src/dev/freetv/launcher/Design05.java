package dev.freetv.launcher;

import android.graphics.Canvas;

import java.util.ArrayList;
import java.util.List;

/** Accueil n° 5 : BRUTALIST WEB. */
final class Design05 extends Design {

    @Override
    void draw(Canvas c) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        float cwid = tw(clk, BLACK, 128) * 0.95f + (sub.isEmpty() ? 0 : tw(sub.trim(), MONOB, 33) + 8) + 32;
        fill(c, 20, 14, 20 + cwid, 142, k);
        clock(c, 36, 20, 128, BLACK, wh, L, -0.05f);
        float dl0 = 20 + cwid + 18;
        box(c, dl0, 14, 940, 142, 6, k);
        t(c, fit(upper(dshort), 940 - dl0 - 32, BLACK, 40), dl0 + 16, 38, 40, BLACK, k, L);
        t(c, fit((wxl.isEmpty() ? "" : wxl + " · ") + net, 940 - dl0 - 32, SANSB, 20), dl0 + 16, 92, 20, SANSB, k, L);
        float gw = (920 - 54) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 20 + (i % 4) * (gw + 18);
            float t = 160 + (i / 4) * 112;
            boolean on = cur(i);
            fill(c, l + 8, t + 8, l + gw + 8, t + 94 + 8, k);
            fill(c, l, t, l + gw, t + 94, on ? k : wh);
            box(c, l, t, l + gw, t + 94, 6, k);
            t(c, glyph(i), l + 14, t + 12, 24, BLACK, on ? wh : k, L);
            t(c, fit(upper(apps.get(i)), gw - 28, BLACK, 26), l + 14, t + 56, 26, BLACK, on ? wh : k, L);
            hit(i, l, t, l + gw, t + 94);
        }
        List<String[]> ms = new ArrayList<String[]>();
        if (!news.isEmpty()) {
            StringBuilder sb = new StringBuilder("* " + srcU() + " * ");
            for (String s : news) {
                sb.append(s).append(" * ");
            }
            ms.add(new String[] {"", sb.toString()});
        }
        if (!tk.isEmpty()) {
            ms.add(new String[] {"k", tkJoin(" * ") + " * "});
        }
        for (int i = 0; i < ms.size(); i++) {
            float b = 540 - 6 - (ms.size() - 1 - i) * 48;
            float t = b - 50;
            boolean dark = "k".equals(ms.get(i)[0]);
            fill(c, 0, t, 960, b, dark ? k : wh);
            fill(c, 0, t, 960, t + 6, k);
            fill(c, 0, b - 6, 960, b, k);
            marquee(c, ms.get(i)[1], 0, t + 6, 960, b - 6, 24, SANSB, dark ? wh : k);
        }
    }
}
