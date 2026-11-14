package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Accueil n° 13 : HUD SCI-FI. */
final class Design13 extends Design {

    @Override
    void draw(Canvas c) {
        int wh = 0xFFFFFFFF;
        int gray = 0xFF8C8C8C;
        hudPanel(c, 14, 14, 334, 344, "HEURE LOCALE");
        float cx = 174;
        float cy = 190;
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6);
            float r1 = 142;
            float r2 = i % 5 != 0 ? 148 : 156;
            line(c, cx + r1 * (float) Math.sin(a), cy - r1 * (float) Math.cos(a), cx + r2 * (float) Math.sin(a), cy - r2 * (float) Math.cos(a),
                1, i % 5 != 0 ? 0xFF555555 : wh);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(col(0xFF333333));
        c.drawCircle(cx, cy, 118, p);
        p.setStrokeWidth(6);
        p.setColor(col(wh));
        rf.set(cx - 118, cy - 118, cx + 118, cy + 118);
        c.drawArc(rf, -90, 360f * Math.max(1, minute) / 60f, false, p);
        p.setStyle(Paint.Style.FILL);
        t(c, clk, cx, cy - 34, clk.length() > 4 ? 54 : 62, MONO, wh, C);
        t(c, sub.trim(), cx, cy + 26, 18, MONO, gray, C);
        t(c, fit(upper(date), 200, MONO, 16), cx, cy + 50, 16, MONO, gray, C);
        // favoris
        float gw = (596 - 36) / 4f;
        for (int i = 0; i < na(); i++) {
            float l = 350 + (i % 4) * (gw + 12);
            float t = 14 + (i / 4) * 137;
            float b = t + 125;
            boolean on = cur(i);
            if (on) {
                fill(c, l, t, l + gw, b, 0x24FFFFFF);
                box(c, l - 5, t - 5, l + gw + 5, b + 5, 1, wh);
            }
            box(c, l, t, l + gw, b, 1, on ? wh : 0xFF555555);
            t(c, glyph(i), l + gw / 2f, t + 26, 42, MONO, wh, C);
            t(c, fit(apps.get(i), gw - 16, MONO, 20), l + gw / 2f, t + 82, 20, MONO, wh, C);
            hit(i, l, t, l + gw, b);
        }
        if (!news.isEmpty()) {
            hudPanel(c, 350, 290, 946, 420, "FEED // " + srcU());
            float y = 322;
            for (int i = 0; i < news.size(); i++) {
                t(c, fit((i == 0 ? "> " : "· ") + news.get(i), 570, MONO, 18), 362, y, 18, MONO, wh, L);
                y += 26;
            }
        }
        hudPanel(c, 14, 358, 334, 526, "CONDITIONS");
        String[] cond = {wxl.isEmpty() ? "METEO OFF" : upper(wxl), net, (news.isEmpty() ? "FLUX OFF" : "FLUX ACTIF") + " · " + (tk.isEmpty() ? "COURS OFF" : "COURS ACTIFS")};
        for (int i = 0; i < cond.length; i++) {
            t(c, fit(cond[i], 296, MONO, 18), 26, 390 + i * 28, 18, MONO, gray, L);
        }
        if (!tk.isEmpty()) {
            hudPanel(c, 350, 434, 946, 526, "MARCHES");
            float slot = 576f / 3f;
            for (int i = 0; i < Math.min(6, tk.size()); i++) {
                t(c, fit(tk.get(i).line(), slot - 8, MONO, 16), 362 + (i % 3) * slot, 466 + (i / 3) * 24, 16, MONO, wh, L);
            }
        }
    }

    private void hudPanel(Canvas c, float l, float t, float r, float b, String title) {
        int wh = 0xFFFFFFFF;
        box(c, l, t, r, b, 1, 0xFF2C2C2C);
        float k = 16;
        fill(c, l, t, l + k, t + 2, wh);
        fill(c, l, t, l + 2, t + k, wh);
        fill(c, r - k, t, r, t + 2, wh);
        fill(c, r - 2, t, r, t + k, wh);
        fill(c, l, b - 2, l + k, b, wh);
        fill(c, l, b - k, l + 2, b, wh);
        fill(c, r - k, b - 2, r, b, wh);
        fill(c, r - 2, b - k, r, b, wh);
        t(c, title, l + 12, t + 10, 13, MONO, 0xFF8C8C8C, L, 0.3f);
    }
}
