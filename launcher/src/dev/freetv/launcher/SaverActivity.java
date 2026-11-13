package dev.freetv.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/**
 * Économiseur lancé par l'accueil après la période d'inactivité choisie (ou à la demande).
 * N'importe quelle touche de la télécommande le quitte, sans déclencher d'autre action.
 * L'écran n'est pas maintenu allumé : la mise en veille système reste prioritaire.
 */
public class SaverActivity extends Activity {

    private SaverView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int style = getIntent().getIntExtra("style", new Cfg(this).get(Cfg.SAVERSTYLE));
        view = new SaverView(this, style);
        setContentView(view);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.start();
    }

    @Override
    protected void onPause() {
        view.stop();
        super.onPause();
        finish(); // au réveil ou en sortant, on revient directement à l'accueil
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE
            || k == KeyEvent.KEYCODE_POWER || k == KeyEvent.KEYCODE_HOME) {
            return super.dispatchKeyEvent(e);
        }
        if (e.getAction() == KeyEvent.ACTION_UP) {
            finish();
        }
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        finish();
        return true;
    }
}
