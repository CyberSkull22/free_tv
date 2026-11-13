package dev.freetv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

/**
 * Économiseur d'écran monochrome. Anti-marquage OLED : rien ne reste fixe — l'horloge change de place
 * chaque minute, la photo glisse lentement, le bloc animé rebondit, et l'intensité est réduite.
 * Styles : 0 horloge, 1 horloge + date, 2 photo (fond d'écran importé), 3 animé, 4 écran noir.
 */
final class SaverView extends View {

    private final Cfg cfg;
    private final int style;
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint box = new Paint();
    private final Random rnd = new Random();
    private Bitmap photo;
    private float x = -1;
    private float y = -1;
    private float vx = 2.2f;
    private float vy = 1.6f;
    private long moved;
    private long t0 = System.currentTimeMillis();
    private boolean running;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!running) {
                return;
            }
            invalidate();
            postDelayed(this, style == 3 ? 33 : style == 2 ? 50 : 1000);
        }
    };

    SaverView(Context c, int style) {
        super(c);
        cfg = new Cfg(c);
        int s = style;
        if (s == 2) {
            photo = Backdrop.load(c);
            if (photo == null) {
                s = 1; // pas de photo importée : horloge + date
            }
        }
        this.style = s;
        big.setColor(0xFFB0B0B0);
        big.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        small.setColor(0xFF808080);
        small.setTypeface(Typeface.MONOSPACE);
        box.setColor(0xFF9A9A9A);
        setBackgroundColor(0xFF000000);
        setKeepScreenOn(false);
    }

    void start() {
        if (!running) {
            running = true;
            post(frame);
        }
    }

    void stop() {
        running = false;
        removeCallbacks(frame);
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || style == 4) {
            return;
        }
        Date now = new Date();
        String time = new SimpleDateFormat(cfg.h24() ? "HH:mm" : "h:mm", Locale.ROOT).format(now);
        String date = new SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now).toUpperCase(Locale.getDefault());
        big.setTextSize(h / 6f);
        small.setTextSize(h / 26f);
        float tw = big.measureText(time);

        if (style == 2) {
            long el = System.currentTimeMillis() - t0;
            float scale = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight()) * 1.15f;
            int dw = Math.round(photo.getWidth() * scale);
            int dh = Math.round(photo.getHeight() * scale);
            int dx = (int) (-(dw - w) * (0.5 + 0.5 * Math.sin(el / 30000.0)));
            int dy = (int) (-(dh - h) * (0.5 + 0.5 * Math.cos(el / 41000.0)));
            Paint p = new Paint();
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0f);
            m.postConcat(new ColorMatrix(new float[] {0.7f, 0, 0, 0, 0, 0, 0.7f, 0, 0, 0, 0, 0, 0.7f, 0, 0, 0, 0, 0, 1, 0}));
            p.setColorFilter(new ColorMatrixColorFilter(m));
            c.drawBitmap(photo, new Rect(0, 0, photo.getWidth(), photo.getHeight()), new Rect(dx, dy, dx + dw, dy + dh), p);
            small.setTextSize(h / 18f);
            c.drawText(time, w - small.measureText(time) - w / 30f, h - h / 20f, small);
            return;
        }

        if (style == 3) {
            float bw = tw + h / 12f;
            float bh = h / 5f;
            if (x < 0) {
                x = rnd.nextInt(Math.max(1, (int) (w - bw)));
                y = rnd.nextInt(Math.max(1, (int) (h - bh)));
            }
            x += vx;
            y += vy;
            if (x < 0 || x + bw > w) {
                vx = -vx;
                x = Math.max(0, Math.min(w - bw, x));
            }
            if (y < 0 || y + bh > h) {
                vy = -vy;
                y = Math.max(0, Math.min(h - bh, y));
            }
            c.drawRect(x, y, x + bw, y + bh, box);
            big.setColor(0xFF000000);
            c.drawText(time, x + (bw - tw) / 2, y + bh * 0.72f, big);
            big.setColor(0xFFB0B0B0);
            return;
        }

        // horloge : nouvelle position chaque minute (anti-marquage)
        long minute = System.currentTimeMillis() / 60000L;
        if (minute != moved || x < 0) {
            moved = minute;
            float bh = h / 6f + (style == 1 ? h / 14f : 0);
            x = rnd.nextInt(Math.max(1, (int) (w - tw - w / 20f))) + w / 40f;
            y = rnd.nextInt(Math.max(1, (int) (h - bh - h / 10f))) + h / 6f;
        }
        c.drawText(time, x, y, big);
        if (style == 1) {
            c.drawText(date, x, y + h / 14f, small);
        }
    }
}
