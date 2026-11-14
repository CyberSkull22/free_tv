package dev.freetv.launcher;

import android.graphics.Canvas;

import java.util.List;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 12 : MENU RPG. */
final class Design12 extends Design {

    @Override
    void draw(Canvas c) {
        int wh = 0xFFFFFFFF;
        int gray = 0xFF8C8C8C;
        rpgBox(c, 12, 12, 668, 162, "TIME");
        float cw = 0;
        for (int i = 0; i < clk.length(); i++) {
            cw += clk.charAt(i) == ':' ? 25 : 60;
        }
        pixel(c, clk, 34, 62, 10, wh);
        if (!sub.isEmpty()) {
            t(c, sub.trim(), 34 + cw + 6, 62, 22, MONOB, wh, L);
        }
        rpgBox(c, 678, 12, 948, 412, "GOLD");
        float y = 48;
        if (tk.isEmpty()) {
            t(c, "HORS LIGNE", 700, y, 22, MONOB, wh, L);
            y += 34;
        }
        for (Tick k : tk) {
            t(c, k.s, 700, y, 22, MONOB, wh, L);
            t(c, k.p, 926, y, 22, MONOB, wh, R);
            y += 34;
        }
        para(c, upper(dshort) + (wxl.isEmpty() ? "" : " · " + wxl), 700, y + 6, 226, 16, 1.2f, MONO, gray, 2);
        rpgBox(c, 12, 172, 668, 412, "COMMANDES");
        float gw = (620 - 24) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 30 + (i % 4) * (gw + 8);
            float t = 212 + (i / 4) * 86;
            if (cur(i)) {
                tri(c, l, t + 18, 16, true, wh);
            }
            tc(c, fit(apps.get(i), gw - 26, MONOB, 23), l + 24, t + 26, 23, MONOB, wh, L);
            hit(i, l, t, l + gw, t + 52);
        }
        rpgBox(c, 12, 422, 948, 528, null);
        if (!news.isEmpty()) {
            float wsrc = t(c, srcU() + " > ", 34, 440, 24, MONOB, gray, L);
            List<String> lines = wrap(news.get(0), 880 - wsrc, MONOB, 24, 1);
            String first = lines.isEmpty() ? "" : lines.get(0);
            t(c, first, 34 + wsrc, 440, 24, MONOB, wh, L);
            String rest = news.get(0).length() > first.replace("…", "").length() ? news.get(0).substring(Math.min(news.get(0).length(), first.replace("…", "").length())).trim() : "";
            if (first.endsWith("…")) {
                rest = "";
            }
            if (!rest.isEmpty()) {
                t(c, fit(rest, 860, MONOB, 24), 34, 472, 24, MONOB, wh, L);
            }
        } else {
            t(c, "Rien a signaler.", 34, 440, 24, MONOB, gray, L);
        }
        if (blink()) {
            tri(c, 912, 496, 16, false, wh);
        }
    }

    private void rpgBox(Canvas c, float l, float t, float r, float b, String title) {
        fill(c, l, t, r, b, 0xFF000000);
        box(c, l, t, r, b, 2, 0xFFFFFFFF);
        box(c, l + 4, t + 4, r - 4, b - 4, 2, 0xFFFFFFFF);
        if (title != null) {
            t(c, title, l + 22, t + 14, 16, MONO, 0xFF8C8C8C, L, 0.2f);
        }
    }
}
