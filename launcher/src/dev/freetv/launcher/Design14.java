package dev.freetv.launcher;

import android.graphics.Canvas;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 14 : TABLEUR. */
final class Design14 extends Design {

    @Override
    void draw(Canvas c) {
        int k = 0xFF000000;
        int grid = 0xFFD4D4D4;
        int head = 0xFFF0F0F0;
        int gray = 0xFF555555;
        fill(c, 0, 0, 960, 28, 0xFFF3F3F3);
        line(c, 0, 28, 960, 28, 1, 0xFFC6C6C6);
        float x = 12;
        x += tc(c, "FREE_TV.xlsx", x, 14, 16, SANSB, k, L) + 22;
        for (String m : new String[] {"Fichier", "Accueil", "Donnees"}) {
            x += tc(c, m, x, 14, 16, SANS, k, L) + 22;
        }
        line(c, 0, 56, 960, 56, 1, 0xFFC6C6C6);
        tc(c, "A1", 12, 42, 17, SANS, k, L);
        line(c, 46, 28, 46, 56, 1, 0xFFC6C6C6);
        tc(c, "fx", 58, 42, 17, SANS, k, L);
        line(c, 86, 28, 86, 56, 1, 0xFFC6C6C6);
        tc(c, "=MAINTENANT()", 98, 42, 17, MONO, k, L);

        float cw = (960 - 34) / 8f;
        float[] rows = {56, 78, 124, 170, 234, 298, 330, 360, 390, 420, 450};
        // en-têtes
        fill(c, 0, 56, 960, 78, head);
        for (int i = 0; i < 8; i++) {
            tc(c, String.valueOf((char) ('A' + i)), 34 + i * cw + cw / 2f, 67, 15, SANS, gray, C);
        }
        int lastRow = 4 + (news.isEmpty() ? 0 : 1) + Math.min(4, tk.size());
        float bottom = rows[Math.min(rows.length - 1, lastRow + 1)];
        fill(c, 0, 78, 34, bottom, head);
        for (int r = 1; r <= lastRow; r++) {
            tc(c, String.valueOf(r), 17, (rows[r] + rows[r + 1]) / 2f, 15, SANS, gray, C);
        }
        for (int i = 0; i <= 8; i++) {
            line(c, 34 + i * cw, 56, 34 + i * cw, bottom, 1, grid);
        }
        for (float y : rows) {
            if (y <= bottom) {
                line(c, 0, y, 960, y, 1, grid);
            }
        }
        line(c, 34, 56, 34, bottom, 1, grid);
        // A1:D2 horloge, E1:H1 date, E2:H2 état
        fill(c, 35, 79, 34 + 4 * cw - 1, 169, 0xFFFFFFFF);
        clock(c, 44, 86, 80, SANSB, k, L, 0f);
        fill(c, 34 + 4 * cw + 1, 79, 959, 123, 0xFFFFFFFF);
        tc(c, fit(date, 4 * cw - 20, SANS, 30), 34 + 4 * cw + 10, 101, 30, SANS, k, L);
        fill(c, 34 + 4 * cw + 1, 125, 959, 169, 0xFFFFFFFF);
        tc(c, fit((wxl.isEmpty() ? "" : wxl + " · ") + net, 4 * cw - 20, SANS, 22), 34 + 4 * cw + 10, 147, 22, SANS, gray, L);
        // favoris : lignes 3 et 4, cellules de 2 colonnes
        for (int i = 0; i < na(); i++) {
            float l = 34 + (i % 4) * 2 * cw;
            float t = rows[3 + i / 4];
            float r = l + 2 * cw;
            float b = rows[4 + i / 4];
            fill(c, l + 1, t + 1, r - 1, b - 1, 0xFFFFFFFF);
            t(c, glyph(i) + " · F" + (i + 1), l + 10, t + 8, 14, SANS, 0xFF666666, L);
            t(c, fit(apps.get(i), 2 * cw - 20, SANSB, 28), l + 10, t + 26, 28, SANSB, k, L);
            if (cur(i)) {
                box(c, l, t, r, b, 4, k);
            }
            hit(i, l, t, r, b);
        }
        int row = 5;
        if (!news.isEmpty()) {
            float t = rows[row];
            float wsrc = tc(c, srcU(), 44, t + 16, 18, SANSB, k, L);
            tc(c, fit(" · " + news.get(0), 900 - wsrc, SANS, 18), 44 + wsrc, t + 16, 18, SANS, k, L);
            row++;
        }
        for (int i = 0; i < Math.min(4, tk.size()); i++, row++) {
            Tick tt = tk.get(i);
            float cy = (rows[row] + rows[row + 1]) / 2f;
            tc(c, tt.s, 44, cy, 18, SANSB, k, L);
            tc(c, tt.p, 44 + 2 * cw, cy, 18, SANS, k, L);
            float bw = 40 + (float) Math.min(4, Math.abs(tt.c)) * 40;
            fill(c, 44 + 4 * cw, cy - 7, 44 + 4 * cw + bw, cy + 7, k);
            tc(c, tt.pct(), 44 + 4 * cw + bw + 8, cy, 18, SANS, k, L);
        }
        // onglets
        fill(c, 0, 512, 960, 540, 0xFFF3F3F3);
        line(c, 0, 512, 960, 512, 1, 0xFFC6C6C6);
        float tx = 0;
        String[] tabs = {"Accueil", "Applis", "Infos", "Bourse"};
        for (int i = 0; i < tabs.length; i++) {
            float wdt = tw(tabs[i], i == 0 ? SANSB : SANS, 16) + 28;
            if (i == 0) {
                fill(c, tx, 511, tx + wdt, 540, 0xFFFFFFFF);
                fill(c, tx, 511, tx + wdt, 514, k);
            }
            tc(c, tabs[i], tx + 14, 527, 16, i == 0 ? SANSB : SANS, k, L);
            line(c, tx + wdt, 512, tx + wdt, 540, 1, 0xFFC6C6C6);
            tx += wdt;
        }
    }
}
