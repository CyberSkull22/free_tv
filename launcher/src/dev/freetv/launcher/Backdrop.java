package dev.freetv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Fond d'écran monochrome dessiné en code : uni, grille, trame (lignes), points, diagonales, ou image
 * importée (convertie en niveaux de gris et assombrie pour garder le texte lisible).
 * Mode animé : le motif glisse lentement (1 px toutes les 80 ms), arrêté quand l'accueil est en pause.
 */
final class Backdrop extends View {

    static final String FILE = "wall.jpg";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int style;
    private final int fg;
    private final int bg;
    private final boolean animated;
    private Bitmap image;
    private float offset;
    private boolean running;

    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (!running) {
                return;
            }
            offset += 1f;
            invalidate();
            postDelayed(this, 80);
        }
    };

    Backdrop(Context c, Ui ui, boolean safe) {
        super(c);
        style = safe ? 0 : ui.cfg.get(Cfg.WALL);
        fg = ui.fg;
        bg = ui.bg;
        animated = !safe && ui.cfg.get(Cfg.WALLANIM) == 1 && style != 0;
        if (style == 5) {
            image = load(c);
        }
        paint.setColor(Ui.alpha(fg, ui.light ? 40 : 34));
        paint.setStrokeWidth(Math.max(1, ui.dp(1)));
    }

    static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    static Bitmap load(Context c) {
        File f = file(c);
        if (!f.exists()) {
            return null;
        }
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /** Copie une image (clé USB...) en JPEG gris 1920 px max dans le dossier privé de l'appli. */
    static boolean importImage(Context c, InputStream in) {
        try {
            File tmp = new File(c.getCacheDir(), "wall.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                }
            } finally {
                in.close();
                out.close();
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(tmp.getAbsolutePath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 1920 || o.outHeight / (sample * 2) >= 1080) {
                sample *= 2;
            }
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap src = BitmapFactory.decodeFile(tmp.getAbsolutePath(), o);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            if (src == null) {
                return false;
            }
            Bitmap gray = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.RGB_565);
            Canvas cv = new Canvas(gray);
            Paint p = new Paint();
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0f);
            p.setColorFilter(new ColorMatrixColorFilter(m));
            cv.drawBitmap(src, 0, 0, p);
            src.recycle();
            FileOutputStream f = new FileOutputStream(file(c));
            try {
                gray.compress(Bitmap.CompressFormat.JPEG, 88, f);
            } finally {
                f.close();
            }
            gray.recycle();
            return true;
        } catch (Exception | OutOfMemoryError e) {
            Diag.log(c, "IMPORT IMAGE : " + e);
            return false;
        }
    }

    void start() {
        if (animated && !running) {
            running = true;
            postDelayed(step, 80);
        }
    }

    void stop() {
        running = false;
        removeCallbacks(step);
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
        c.drawColor(bg);
        int g = Math.max(24, w / 40);
        float o = offset % g;
        switch (style) {
            case 1: // grille
                for (float x = -g + o; x < w; x += g) {
                    c.drawLine(x, 0, x, h, paint);
                }
                for (float y = -g + o; y < h; y += g) {
                    c.drawLine(0, y, w, y, paint);
                }
                break;
            case 2: // trame
                for (float y = -4 + (offset % 4); y < h; y += 4) {
                    c.drawLine(0, y, w, y, paint);
                }
                break;
            case 3: // points
                for (float x = -g + o; x < w; x += g / 2f) {
                    for (float y = -g + o; y < h; y += g / 2f) {
                        c.drawCircle(x, y, 1.5f, paint);
                    }
                }
                break;
            case 4: // diagonales
                for (float x = -h + o * 2; x < w; x += g) {
                    c.drawLine(x, 0, x + h, h, paint);
                }
                break;
            case 5:
                if (image != null) {
                    Rect src = new Rect(0, 0, image.getWidth(), image.getHeight());
                    float scale = Math.max(w / (float) image.getWidth(), h / (float) image.getHeight());
                    int dw = Math.round(image.getWidth() * scale);
                    int dh = Math.round(image.getHeight() * scale);
                    int dx = (w - dw) / 2;
                    int dy = (h - dh) / 2;
                    if (animated) {
                        dx += (int) (Math.sin(offset / 400.0) * (dw - w) / 2);
                    }
                    c.drawBitmap(image, src, new Rect(dx, dy, dx + dw, dy + dh), null);
                    c.drawColor(Ui.alpha(bg, 150)); // voile pour la lisibilité
                }
                break;
            default:
                break;
        }
    }
}
