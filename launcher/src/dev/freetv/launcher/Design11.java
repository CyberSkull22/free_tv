package dev.freetv.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Shader;
import android.view.View;

/** Accueil n° 11 : BUREAU 1-BIT 1984. */
final class Design11 extends Design {

    @Override
    void draw(Canvas c) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        int key = col(k) ^ (col(wh) * 31);
        if (checker == null || checkerKey != key) {
            Bitmap bm = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    bm.setPixel(x, y, ((x / 2 + y / 2) % 2 == 0) ? col(k) : col(wh));
                }
            }
            checker = new BitmapShader(bm, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            checkerKey = key;
        }
        p.setShader(checker);
        c.drawRect(0, 0, 960, 540, p);
        p.setShader(null);
        // barre de menus
        fill(c, 0, 0, 960, 30, wh);
        fill(c, 0, 30, 960, 33, k);
        fill(c, 16, 8, 30, 22, k);
        float x = 46;
        for (String m : new String[] {"File", "Edit", "View", "Special"}) {
            x += tc(c, m, x, 15, 22, MONOB, k, L) + 22;
        }
        tc(c, dshort + " · " + clockFull(), 944, 15, 22, MONOB, k, R);
        // icônes
        for (int i = 0; i < na(); i++) {
            float l = 24 + (i % 4) * 138;
            float t = 54 + (i / 4) * 138;
            boolean on = cur(i);
            float il = l + 20;
            fill(c, il + 3, t + 3, il + 87, t + 75, k);
            fill(c, il, t, il + 84, t + 72, on ? k : wh);
            box(c, il, t, il + 84, t + 72, 3, k);
            tc(c, glyph(i), il + 42, t + 36, 40, MONOB, on ? wh : k, C);
            String nm = apps.get(i).length() > 9 ? apps.get(i).substring(0, 8) + "." : apps.get(i);
            float nw = tw(nm, MONO, 18) + 10;
            fill(c, l + 62 - nw / 2f, t + 78, l + 62 + nw / 2f, t + 100, on ? k : wh);
            tc(c, nm, l + 62, t + 89, 18, MONO, on ? wh : k, C);
            hit(i, l, t, l + 124, t + 102);
        }
        // fenêtres
        float wy = macWindow(c, 600, 50, 930, 192, "Horloge");
        float cwid = 0;
        String full = clk;
        for (int i = 0; i < full.length(); i++) {
            cwid += full.charAt(i) == ':' ? 2.5f * 10 : 6 * 10;
        }
        pixel(c, clk, 765 - (cwid - 10) / 2f, wy + 10, 10, k);
        t(c, fit(date + (wxl.isEmpty() ? "" : " · " + wxl), 310, MONO, 18), 765, wy + 90, 18, MONO, k, C);
        if (!news.isEmpty()) {
            float ny = macWindow(c, 600, 204, 930, 418, src);
            for (String s : news) {
                ny = para(c, "• " + s, 610, ny + 4, 310, 17, 1.2f, MONO, k, 3);
            }
        }
        if (!tk.isEmpty()) {
            float ty = macWindow(c, 24, 430, 930, 492, "Cours");
            marquee(c, tkJoin("   ·   ") + "   ·   ", 27, ty, 927, 489, 22, MONOB, k);
        }
    }

    /** Fenêtre « Macintosh » : barre de titre rayée, ombre dure. Renvoie le haut du contenu. */
    private float macWindow(Canvas c, float l, float t, float r, float b, String title) {
        int k = 0xFF000000;
        int wh = 0xFFFFFFFF;
        fill(c, l + 4, t + 4, r + 4, b + 4, k);
        fill(c, l, t, r, b, wh);
        box(c, l, t, r, b, 3, k);
        for (float y = t + 5; y < t + 26; y += 4) {
            fill(c, l + 3, y, r - 3, y + 2, k);
        }
        fill(c, l, t + 26, r, t + 29, k);
        float tw0 = tw(title, MONOB, 18) + 20;
        float cx = (l + r) / 2f;
        fill(c, cx - tw0 / 2f, t + 3, cx + tw0 / 2f, t + 26, wh);
        tc(c, title, cx, t + 15, 18, MONOB, k, C);
        return t + 32;
    }
}
