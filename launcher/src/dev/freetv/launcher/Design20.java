package dev.freetv.launcher;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.SweepGradient;

import dev.freetv.launcher.Home.Tick;

/** Accueil n° 20 : RADAR-HORLOGE. */
final class Design20 extends Design {

    @Override
    void draw(Canvas c) {
        int wh = 0xFFFFFFFF;
        int k = 0xFF000000;
        float cx = 270;
        float cy = 270;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(col(0xFF444444));
        c.drawCircle(cx, cy, 210, p);
        c.drawCircle(cx, cy, 150, p);
        c.drawCircle(cx, cy, 90, p);
        p.setStrokeWidth(2);
        p.setColor(col(wh));
        p.setPathEffect(new DashPathEffect(new float[] {1, 6.9f}, 0));
        c.drawCircle(cx, cy, 210, p);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        // balayage
        float a = anim ? (secs() % 8f) / 8f * 360f : 300f;
        int w0 = col(0x00FFFFFF);
        SweepGradient sg = new SweepGradient(cx, cy, new int[] {w0, w0, col(0x26FFFFFF), col(0x73FFFFFF)}, new float[] {0f, 0.83f, 0.997f, 1f});
        Matrix m = new Matrix();
        m.setRotate(a - 90f, cx, cy);
        sg.setLocalMatrix(m);
        p.setShader(sg);
        c.drawCircle(cx, cy, 205, p);
        p.setShader(null);
        // applis autour du cadran
        int n = na();
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(i * 360.0 / Math.max(1, n));
            float x = cx + 205 * (float) Math.sin(ang);
            float y = cy - 205 * (float) Math.cos(ang);
            float l = x - 75;
            float t = y - 24;
            boolean on = cur(i);
            fill(c, l, t, l + 150, t + 48, on ? wh : k);
            box(c, l, t, l + 150, t + 48, 2, wh);
            tc(c, fit(apps.get(i), 136, on ? MONOB : MONO, 22), x, y, 22, on ? MONOB : MONO, on ? k : wh, C);
            hit(i, l, t, l + 150, t + 48);
        }
        clock(c, cx, cy - 60, clk.length() > 4 ? 84 : 96, MONO, wh, C, 0f);
        t(c, fit(upper(date), 230, MONO, 18), cx, cy + 40, 18, MONO, wh, C);
        t(c, upper(wxl), cx, cy + 64, 18, MONO, wh, C);
        // panneau de droite
        float l = 545;
        float r = 940;
        float y = 20;
        if (!news.isEmpty()) {
            t(c, srcU(), l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            y += 30;
            for (String s : news) {
                y = para(c, "> " + s, l, y, r - l, 18, 1.2f, MONO, wh, 3) + 6;
            }
            y += 6;
        }
        if (!tk.isEmpty()) {
            t(c, "MARCHES", l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            y += 30;
            for (Tick tt : tk) {
                t(c, tt.s, l, y, 20, MONO, wh, L);
                t(c, tt.p + " " + tt.pct(), r, y, 20, MONO, wh, R);
                y += 28;
            }
        }
        if (news.isEmpty() && tk.isEmpty()) {
            t(c, "HORS LIGNE", l, y, 14, MONO, 0xFF8C8C8C, L, 0.3f);
            line(c, l, y + 20, r, y + 20, 1, 0xFF444444);
            t(c, "Heure et favoris seulement.", l, y + 30, 18, MONO, wh, L);
        }
    }
}
