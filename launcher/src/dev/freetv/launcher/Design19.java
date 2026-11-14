package dev.freetv.launcher;

import android.graphics.Canvas;

/** Accueil n° 19 : TABLEAU DES DEPARTS. */
final class Design19 extends Design {

    @Override
    void draw(Canvas c) {
        float x = 22;
        for (int i = 0; i < clk.length(); i++) {
            char ch = clk.charAt(i);
            if (ch == ':') {
                tc(c, ":", x + 20, 76, 100, MONOB, 0xFFF0F0F0, C);
                x += 46;
            } else {
                flap(c, String.valueOf(ch), x, 16, 78, 120, 100, false, false, 1f);
                x += 84;
            }
        }
        float dx = x + 24;
        String l1 = dl.length > 0 ? dl[0] : "";
        String l2 = (dl.length > 1 ? dl[1] : "") + (sub.isEmpty() ? "" : " " + sub.trim());
        flapRow(c, l1, dx, 36, 10, false, false, 1f);
        flapRow(c, l2, dx, 80, 14, false, false, 1f);
        t(c, "FAVORIS", 22, 150, 14, MONO, 0xFF8C8C8C, L, 0.3f);
        float colW = (916 - 20) / 2f;
        // retournement périodique (toutes les 6 s), à la manière d'un vrai tableau
        float cyc = (secs() % 6f) / 6f;
        float flip = cyc > 0.92f ? Math.abs((float) Math.cos((cyc - 0.92f) / 0.08f * Math.PI)) : 1f;
        for (int i = 0; i < na(); i++) {
            float l = 22 + (i % 2) * (colW + 20);
            float t = 172 + (i / 2) * 40;
            flapRow(c, (i + 1) + " " + apps.get(i), l, t, 14, cur(i), false, flip);
            hit(i, l, t, l + 14 * 27, t + 34);
        }
        float y = 172 + 4 * 40 + 6;
        if (!news.isEmpty()) {
            t(c, srcU(), 22, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            flapRow(c, news.get(0), 22, y + 20, 33, false, false, 1f);
            y += 66;
        }
        if (!tk.isEmpty()) {
            t(c, "BOURSE", 22, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(3, tk.size()); i++) {
                sb.append(i > 0 ? "  " : "").append(tk.get(i).s).append(' ').append(tk.get(i).p);
            }
            flapRow(c, sb.toString(), 22, y + 20, 33, false, true, 1f);
        }
    }

    private void flapRow(Canvas c, String s, float x, float top, int n, boolean inverted, boolean dim, float sy) {
        String u = upper(s);
        for (int i = 0; i < n; i++) {
            String ch = i < u.length() ? String.valueOf(u.charAt(i)) : " ";
            flap(c, ch, x + i * 27, top, 22, 34, 25, inverted, dim, sy);
        }
    }

    private void flap(Canvas c, String ch, float l, float t, float w, float h, float size, boolean inverted, boolean dim, float sy) {
        c.save();
        c.scale(1f, Math.max(0.05f, sy), l + w / 2f, t + h / 2f);
        fill(c, l, t, l + w, t + h * 0.49f, inverted ? 0xFFF0F0F0 : 0xFF222222);
        fill(c, l, t + h * 0.51f, l + w, t + h, inverted ? 0xFFE0E0E0 : 0xFF161616);
        fill(c, l, t + h * 0.49f, l + w, t + h * 0.51f, inverted ? 0xFFAAAAAA : 0xFF000000);
        tc(c, ch, l + w / 2f, t + h / 2f, size, MONOB, inverted ? 0xFF000000 : dim ? 0xFF666666 : 0xFFF0F0F0, C);
        c.restore();
    }
}
