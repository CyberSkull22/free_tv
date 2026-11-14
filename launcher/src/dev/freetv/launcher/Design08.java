package dev.freetv.launcher;

import android.graphics.Canvas;

/** Accueil n° 8 : NORTON COMMANDER. */
final class Design08 extends Design {

    @Override
    void draw(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        fill(c, 0, 0, 960, 26, wh);
        String bar = tk.isEmpty() ? "FREE_TV > Left  Files  Commands  Options  Right" : "FREE_TV > " + tkJoin(" | ") + " | ";
        if (tk.isEmpty()) {
            tc(c, bar, 12, 13, 20, MONOB, k, L);
        } else {
            marquee(c, bar, 0, 0, 960, 26, 20, MONOB, k);
        }
        float top = 40;
        float bot = 512;
        nortonPanel(c, 10, top, 474, bot, "[ Favoris ]");
        nortonPanel(c, 486, top, 950, bot, "[ Heure ]");
        for (int i = 0; i < na(); i++) {
            float y = top + 20 + i * 40;
            boolean on = cur(i);
            if (on) {
                fill(c, 20, y, 464, y + 40, wh);
            }
            tc(c, fit(apps.get(i), 360, MONO, 27), 28, y + 20, 27, MONO, on ? k : wh, L);
            tc(c, "F" + (i + 1), 456, y + 20, 27, MONO, on ? 0xFF555555 : 0xFF999999, R);
            hit(i, 20, y, 464, y + 40);
        }
        clock(c, 718, top + 26, 112, MONO, wh, C, 0f);
        t(c, fit(date + (wxl.isEmpty() ? "" : " · " + wxl), 440, MONO, 22), 718, top + 150, 22, MONO, wh, C);
        if (!news.isEmpty()) {
            float y = top + 196;
            t(c, srcU(), 500, y, 17, MONOB, wh, L);
            y += 24;
            for (String s : news) {
                y = para(c, "> " + s, 500, y, 436, 17, 1.25f, MONO, wh, 3) + 4;
            }
        }
        float slot = 960f / 8f;
        for (int i = 0; i < 8; i++) {
            float x = i * slot + 4;
            fill(c, x, 520, x + 14, 538, wh);
            tc(c, String.valueOf(i + 1), x + 7, 529, 15, MONOB, k, C);
            if (i < apps.size()) {
                tc(c, fit(apps.get(i), slot - 24, MONO, 15), x + 18, 529, 15, MONO, wh, L);
            }
        }
    }

    private void nortonPanel(Canvas c, float l, float t, float r, float b, String title) {
        int wh = 0xFFFFFFFF;
        box(c, l, t, r, b, 1.3f, wh);
        box(c, l + 3, t + 3, r - 3, b - 3, 1.3f, wh);
        float w = tw(title, MONOB, 20) + 20;
        float cx = (l + r) / 2f;
        fill(c, cx - w / 2f, t - 12, cx + w / 2f, t + 12, 0xFF000000);
        tc(c, title, cx, t, 20, MONOB, wh, C);
    }
}
