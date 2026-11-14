package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;

/** Accueil n° 9 : CRT PHOSPHORE. */
final class Design09 extends Design {

    @Override
    void draw(Canvas c) {
        int fg = 0xFFEEEEEE;
        p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
        clock(c, 32, 18, 180, MONO, fg, L, 0.04f);
        float y = 54;
        List<String> d = new ArrayList<String>();
        for (String s : dl) {
            d.add(upper(s));
        }
        if (!wxl.isEmpty()) {
            d.add(upper(wxl));
        }
        for (String s : d) {
            t(c, s, 910, y, 36, MONO, fg, R);
            y += 40;
        }
        float cw = (888f) / 4f;
        for (int i = 0; i < na(); i++) {
            float x = 36 + (i % 4) * cw;
            float t = 214 + (i / 4) * 56;
            float wd = 0;
            if (cur(i)) {
                p.clearShadowLayer();
                String n = String.valueOf(i + 1);
                float bw = tw(n, MONO, 36) + 14;
                fill(c, x, t + 2, x + bw, t + 46, fg);
                tc(c, n, x + bw / 2f, t + 24, 36, MONO, 0xFF000000, C);
                p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
                wd = bw + 10;
            } else {
                wd = t(c, "[" + (i + 1) + "]", x, t + 8, 34, MONO, fg, L) + 10;
            }
            t(c, fit(apps.get(i), cw - wd - 10, MONO, 34), x + wd, t + 8, 34, MONO, fg, L);
            hit(i, x, t, x + cw - 8, t + 50);
        }
        if (!news.isEmpty() || !tk.isEmpty()) {
            p.clearShadowLayer();
            dash(c, 36, 336, 924, 336, 2, 0xFF888888, 8, 6);
            p.setShadowLayer(10f, 0, 0, col(0x99FFFFFF));
            float ty = 350;
            if (!news.isEmpty()) {
                ty = para(c, "> " + srcU() + " : " + news.get(0), 36, ty, 880, 27, 1.15f, MONO, fg, 2) + 4;
            }
            float end = 36;
            if (!tk.isEmpty()) {
                String s = fit("> " + tkJoin("  "), 860, MONO, 27);
                end = 36 + t(c, s, 36, ty, 27, MONO, fg, L);
            } else {
                ty -= 31;
                end = 36 + tw(fit("> " + srcU() + " : " + news.get(0), 880, MONO, 27), MONO, 27);
            }
            if (blink()) {
                fill(c, end + 10, ty + 2, end + 26, ty + 28, fg);
            }
        }
        p.clearShadowLayer();
        // lignes de balayage + vignettage
        p.setColor(0x57000000);
        for (int yy = 0; yy < 540; yy += 5) {
            c.drawRect(0, yy, 960, yy + 2, p);
        }
        p.setShader(new RadialGradient(480, 270, 560, new int[] {0x00000000, 0x00000000, 0xD9000000}, new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 960, 540, p);
        p.setShader(null);
    }
}
