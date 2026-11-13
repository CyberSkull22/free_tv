package dev.freetv.launcher;

import android.app.Application;

/** Installe le gestionnaire de plantages (journal + compteur du mode sans échec). */
public class FreeTvApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    Diag.noteCrash(FreeTvApp.this, e);
                } catch (Throwable ignored) {
                    // rien : on laisse Android gérer
                }
                if (def != null) {
                    def.uncaughtException(t, e);
                }
            }
        });
    }
}
