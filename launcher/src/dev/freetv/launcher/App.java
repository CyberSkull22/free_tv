package dev.freetv.launcher;

import android.graphics.drawable.Drawable;

/** Une appli lançable de la TV, telle que l'accueil l'affiche (rempli par AppList). */
final class App {
    String pkg;
    String cls;
    String label;
    Drawable art;
    /** Appli TV (LEANBACK_LAUNCHER) plutôt qu'appli Android ordinaire. */
    boolean tv;
    /** art est une bannière TV (format large) et non une icône. */
    boolean banner;
    long installed;
    long updated;
    int category = -1;
    String version = "";
    String desc = "";
}
