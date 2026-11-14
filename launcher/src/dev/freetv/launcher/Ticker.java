package dev.freetv.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Bandeau défilant : le texte est dupliqué et glisse d'une longueur, en boucle, sans coupure. */
final class Ticker extends FrameLayout {

    private final TextView tv;
    private ValueAnimator anim;
    private String text = "";
    private float speedPx = 100f;
    private boolean animate = true;
    private boolean paused;

    Ticker(Context c, int fg, int sp) {
        super(c);
        setClipChildren(true);
        tv = new TextView(c);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        addView(tv, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.START));
    }

    /** @param pxPerSec vitesse en pixels par seconde ; @param animate false = texte fixe, tronqué. */
    void set(String s, float pxPerSec, boolean animate) {
        if (s.equals(text) && pxPerSec == speedPx && animate == this.animate) {
            return;
        }
        text = s;
        speedPx = pxPerSec;
        this.animate = animate;
        rebuild();
    }

    private void rebuild() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        tv.setTranslationX(0f);
        LayoutParams lp = (LayoutParams) tv.getLayoutParams();
        if (!animate || text.isEmpty()) {
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setText(text);
            lp.width = LayoutParams.MATCH_PARENT;
            tv.setLayoutParams(lp);
            return;
        }
        String unit = text + "     ";
        tv.setEllipsize(null);
        tv.setText(unit + unit);
        final float one = tv.getPaint().measureText(unit);
        lp.width = (int) Math.ceil(one * 2f) + 16;
        tv.setLayoutParams(lp);
        anim = ValueAnimator.ofFloat(0f, -one);
        anim.setInterpolator(new LinearInterpolator());
        anim.setDuration((long) (one / Math.max(10f, speedPx) * 1000f));
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                tv.setTranslationX((Float) a.getAnimatedValue());
            }
        });
        if (isAttachedToWindow() && !paused) {
            anim.start();
        }
    }

    /** Couleur du texte (inversée quand le bandeau a le focus). */
    void setTextColor(int c) {
        tv.setTextColor(c);
    }

    /** Met le défilement en pause (accueil caché ou au repos) sans perdre sa position. */
    void setPaused(boolean p) {
        paused = p;
        if (anim == null) {
            return;
        }
        if (p) {
            if (anim.isRunning()) {
                anim.pause();
            }
        } else if (anim.isPaused()) {
            anim.resume();
        } else if (!anim.isStarted() && isAttachedToWindow()) {
            anim.start();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (anim != null && !anim.isStarted() && !paused) {
            anim.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.cancel();
        }
        super.onDetachedFromWindow();
    }
}
