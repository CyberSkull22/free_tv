package dev.freetv.launcher;

import android.graphics.Canvas;

/** Accueil n° 1 : TUI NCURSES. */
final class Design01 extends Design {

    private static final String[] BD = {
        "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111",
    };

    @Override
    void draw(Canvas c) {
        final int W = 90;
        float cw = 10f;
        float size = 16f * cw / tw("M", MONO, 16f);
        float lh = 21f;
        float x0 = 20f;
        float y = 14f;
        int fg = 0xFFFFFFFF;
        float right = x0 + (W + 1.5f) * cw;
        float left = x0 + 0.5f * cw;

        // haut : ─[ FREE_TV ]──── [ PARIS 12C · EN LIGNE ]─
        float mid = y + lh / 2f;
        float top = mid;
        line(c, left, mid, right, mid, 1.5f, fg);
        String hd = "[ FREE_TV ]";
        String rd = "[ " + (wxl.isEmpty() ? "" : upper(wxl) + " · ") + net + " ]";
        fill(c, x0 + 2 * cw, y, x0 + (2 + hd.length()) * cw, y + lh, 0xFF000000);
        t(c, hd, x0 + 2 * cw, y + 2, size, MONO, fg, L);
        float rx = x0 + (W - rd.length()) * cw;
        fill(c, rx, y, rx + rd.length() * cw, y + lh, 0xFF000000);
        t(c, rd, rx, y + 2, size, MONO, fg, L);
        y += lh * 2;

        // horloge en blocs (chaque pixel = 2 cellules)
        float bx = x0 + 3 * cw;
        float col0 = bx;
        p.setColor(col(fg));
        for (int k = 0; k < clk.length(); k++) {
            char ch = clk.charAt(k);
            if (ch >= '0' && ch <= '9') {
                String g = BD[ch - '0'];
                for (int i = 0; i < 15; i++) {
                    if (g.charAt(i) == '1') {
                        fill(c, col0 + (i % 3) * 2 * cw, y + (i / 3) * lh + 1, col0 + (i % 3 + 1) * 2 * cw, y + (i / 3 + 1) * lh - 1, fg);
                    }
                }
                col0 += 8 * cw;
            } else if (ch == ':') {
                fill(c, col0, y + lh + 1, col0 + 2 * cw, y + 2 * lh - 1, fg);
                fill(c, col0, y + 3 * lh + 1, col0 + 2 * cw, y + 4 * lh - 1, fg);
                col0 += 4 * cw;
            }
        }
        String[] side = {sub.trim(), upper(dl[0]), dl.length > 1 ? upper(dl[1]) : ""};
        for (int i = 0; i < side.length; i++) {
            t(c, side[i], x0 + 49 * cw, y + i * lh + 3, size, MONOB, fg, L);
        }
        y += lh * 5;

        y = tuiSep(c, "FAVORIS", x0, y, lh, cw, size, W, fg);
        int n = na();
        for (int i = 0; i < n; i++) {
            float l = x0 + (2 + i * 11) * cw;
            float r = l + 10 * cw;
            float t = y + lh / 2f;
            float b = y + lh * 2.5f;
            if (cur(i)) {
                fill(c, l, t - 4, r, b + 4, fg);
            }
            box(c, l + cw / 2f, t, r - cw / 2f, b, 1.5f, cur(i) ? 0xFF000000 : fg);
            String nm = apps.get(i);
            nm = nm.length() > 8 ? nm.substring(0, 7) + "." : nm;
            t(c, nm, l + cw, y + lh + 2, size, MONO, cur(i) ? 0xFF000000 : fg, L);
            hit(i, l, t, r, b);
        }
        y += lh * 3;

        if (!news.isEmpty()) {
            y = tuiSep(c, srcU() + " (RSS)", x0, y, lh, cw, size, W, fg);
            for (String s : news) {
                fill(c, x0 + 1.4f * cw, y + 3, x0 + 2f * cw, y + lh - 3, fg);
                t(c, fit(s, (W - 4) * cw, MONO, size), x0 + 3 * cw, y + 2, size, MONO, fg, L);
                y += lh;
            }
        }
        if (!tk.isEmpty()) {
            y = tuiSep(c, "MARCHES", x0, y, lh, cw, size, W, fg);
            for (int i = 0; i < tk.size(); i += 3) {
                for (int j = i; j < Math.min(tk.size(), i + 3); j++) {
                    t(c, tk.get(j).line(), x0 + (2 + (j - i) * 29) * cw, y + 2, size, MONO, fg, L);
                }
                y += lh;
            }
        }
        float bot = y + lh / 2f;
        line(c, left, bot, right, bot, 1.5f, fg);
        String k = "[ <-> choisir · OK lancer · MENU actions · BAS toutes les applis ]";
        fill(c, x0 + 2 * cw, y, x0 + (2 + k.length()) * cw, y + lh, 0xFF000000);
        t(c, k, x0 + 2 * cw, y + 2, size, MONO, fg, L);
        line(c, left, top, left, bot, 1.5f, fg);
        line(c, right, top, right, bot, 1.5f, fg);
    }

    private float tuiSep(Canvas c, String title, float x0, float y, float lh, float cw, float size, int w, int fg) {
        float mid = y + lh / 2f;
        line(c, x0 + 0.5f * cw, mid, x0 + (w + 1.5f) * cw, mid, 1.5f, fg);
        String s = " " + title + " ";
        fill(c, x0 + 2 * cw, y, x0 + (2 + s.length()) * cw, y + lh, 0xFF000000);
        t(c, s, x0 + 2 * cw, y + 2, size, MONOB, fg, L);
        return y + lh;
    }
}
