package dev.freetv.launcher;

import android.service.dreams.DreamService;

/**
 * Le même économiseur, proposé au système (Paramètres > Économiseur d'écran > FREE_TV) :
 * il se déclenche alors aussi pendant les autres applis. Non interactif : une touche le ferme.
 */
public class FreeDream extends DreamService {

    private SaverView view;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        int style = new Cfg(this).get(Cfg.SAVERSTYLE);
        view = new SaverView(this, style);
        setContentView(view);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        view.start();
    }

    @Override
    public void onDreamingStopped() {
        view.stop();
        super.onDreamingStopped();
    }
}
