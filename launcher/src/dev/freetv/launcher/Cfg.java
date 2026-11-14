package dev.freetv.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Réglages du launcher, stockés dans les préférences privées de l'appli. */
final class Cfg {

    static final class Opt {
        final String key;
        final String label;
        final int def;
        final String[] vals;

        Opt(String key, String label, int def, String... vals) {
            this.key = key;
            this.label = label;
            this.def = def;
            this.vals = vals;
        }
    }

    // ---- apparence
    static final Opt DESIGN = new Opt("design", "DESIGN DE L'ACCUEIL", 4, designNames());
    static final Opt THEME = new Opt("theme", "THEME", 0, "SOMBRE", "CLAIR", "CONTRASTE ELEVE", "OLED (GRIS)");
    static final Opt ANIM = new Opt("anim", "ANIMATIONS", 0, "NORMALES", "NON", "DOUCES", "FORTES");
    static final Opt FONT = new Opt("font", "TAILLE DU TEXTE", 0, "NORMALE", "GRANDE", "TRES GRANDE", "PETITE");
    static final Opt SOUNDS = new Opt("sounds", "SONS DE NAVIGATION", 0, "NON", "OUI");
    static final Opt WALL = new Opt("wall", "FOND D'ECRAN", 0, "UNI", "GRILLE", "TRAME", "POINTS", "DIAGONALES", "IMAGE");
    static final Opt WALLANIM = new Opt("wallanim", "FOND ANIME", 0, "NON", "OUI");
    static final Opt ALPHA = new Opt("alpha", "TRANSPARENCE DES TUILES", 0, "0 %", "25 %", "50 %");
    // ---- disposition
    static final Opt LAYOUT = new Opt("layout", "DISPOSITION", 0, "COMPLETE", "COMPACTE", "FAVORIS SEULS");
    static final Opt FAVCOLS = new Opt("favcols", "FAVORIS PAR LIGNE", 0, "4", "3", "5", "6");
    static final Opt FAVROWS = new Opt("favrows", "LIGNES DE FAVORIS", 0, "2", "1", "3");
    static final Opt COLS = new Opt("cols", "COLONNES DES LISTES", 0, "AUTO", "4", "5", "6", "7", "8");
    static final Opt TILE = new Opt("tile", "TAILLE DES TUILES", 0, "MOYENNE", "PETITE", "GRANDE");
    static final Opt SORT = new Opt("sort", "TRI DES APPLIS", 0, "NOM", "INSTALLATION RECENTE", "MISE A JOUR RECENTE", "CATEGORIE", "PERSONNALISE");
    static final Opt SHOW = new Opt("show", "AFFICHER", 0, "TOUTES LES APPLIS", "APPLIS TV SEULEMENT", "APPLIS ANDROID SEULEMENT");
    static final Opt RECENT = new Opt("recent", "RECENTES ET NOUVELLES", 0, "OUI", "NON");
    static final Opt DESC = new Opt("desc", "LIGNE DE DESCRIPTION", 0, "OUI", "NON");
    // ---- heure, infos, bourse
    static final Opt CLOCK = new Opt("clock", "FORMAT DE L'HEURE", 0, "24 H", "12 H");
    static final Opt SECS = new Opt("secs", "AFFICHER LES SECONDES", 0, "NON", "OUI");
    static final Opt DATEF = new Opt("datef", "FORMAT DE LA DATE", 0, "VEN. 13 NOV. 2026", "13/11/2026", "VENDREDI 13 NOVEMBRE");
    static final Opt WEATHER = new Opt("weather", "METEO A COTE DE L'HEURE", 0, "OUI", "NON");
    static final Opt CITY = new Opt("city", "VILLE", 0, Feeds.CITIES);
    static final Opt NEWS = new Opt("news", "BANDEAU D'INFOS", 0, "OUI", "NON");
    static final Opt SRC = new Opt("src", "SOURCE", 0, "PROPUBLICA", "FLUX PERSO");
    static final Opt NCOUNT = new Opt("ncount", "NOMBRE DE TITRES", 0, "3", "2", "1");
    static final Opt SPEED = new Opt("speed", "VITESSE DE DEFILEMENT", 0, "MOYENNE", "LENTE", "RAPIDE");
    static final Opt NFREQ = new Opt("nfreq", "MISE A JOUR DES INFOS", 0, "30 MIN", "15 MIN", "60 MIN");
    static final Opt BOURSE = new Opt("bourse", "MINI-BANDEAU BOURSE", 0, "OUI", "NON");
    static final Opt BFREQ = new Opt("bfreq", "MISE A JOUR DES COURS", 0, "15 MIN", "5 MIN", "60 MIN");
    static final Opt NET = new Opt("net", "INTERNET", 0, "NON", "OUI");
    // ---- économiseur, démarrage
    static final Opt SAVER = new Opt("saver", "ECONOMISEUR APRES", 0, "10 MIN", "5 MIN", "15 MIN", "30 MIN", "60 MIN", "JAMAIS");
    static final Opt SAVERSTYLE = new Opt("saverstyle", "STYLE DE L'ECONOMISEUR", 0, "HORLOGE", "HORLOGE + DATE", "PHOTO", "ANIME", "ECRAN NOIR");
    static final Opt STARTUP = new Opt("startup", "AU DEMARRAGE DE LA TV", 0, "ACCUEIL", "DERNIERE ENTREE HDMI", "DERNIERE APPLI");
    // ---- télécommande
    static final String[] ACTION_IDS = {"quick", "search", "settings", "hub", "inputs", "live", "info", "saver", "black", "store", "files", "privacy", "none", "feeds"};
    static final String[] ACTION_NAMES = {"PANNEAU RAPIDE", "RECHERCHE", "PARAMETRES FREE_TV", "REGLAGES ANDROID", "ENTREES / HDMI", "TV EN DIRECT", "INFOS SYSTEME", "ECONOMISEUR", "ECRAN NOIR", "PLAY STORE", "FICHIERS USB", "VIE PRIVEE", "RIEN", "INFOS ET BOURSE"};
    static final Opt KRED = new Opt("kred", "TOUCHE ROUGE", 0, ACTION_NAMES);
    static final Opt KGREEN = new Opt("kgreen", "TOUCHE VERTE", 1, ACTION_NAMES);
    static final Opt KYELLOW = new Opt("kyellow", "TOUCHE JAUNE", 4, ACTION_NAMES);
    static final Opt KBLUE = new Opt("kblue", "TOUCHE BLEUE", 6, ACTION_NAMES);
    static final Opt NUMKEYS = new Opt("numkeys", "TOUCHES 1 A 9", 0, "OUVRENT LES FAVORIS", "RIEN");
    // ---- protection
    static final Opt PROTECT = new Opt("protect", "PIN POUR LES PARAMETRES", 0, "OUI", "NON");
    static final Opt CHILD = new Opt("child", "MODE ENFANT", 0, "NON", "OUI");

    private static final Opt[] ALL = {DESIGN, THEME, ANIM, FONT, SOUNDS, WALL, WALLANIM, ALPHA, LAYOUT, FAVCOLS, FAVROWS, COLS, TILE, SORT, SHOW,
        RECENT, DESC, CLOCK, SECS, DATEF, WEATHER, CITY, NEWS, SRC, NCOUNT, SPEED, NFREQ, BOURSE, BFREQ, NET, SAVER, SAVERSTYLE, STARTUP,
        KRED, KGREEN, KYELLOW, KBLUE, NUMKEYS, PROTECT, CHILD};
    private static final Set<String> DEFAULT_WATCH = new HashSet<String>(Arrays.asList("AAPL", "MSFT", "CAC40", "BTC", "EUR/USD", "OR"));

    /** Raccourcis possibles du panneau rapide (identifiants de Actions). */
    static final String[] QUICK_IDS = {"net", "bt", "search", "store", "inputs", "live", "audio", "display", "saver", "black", "hub", "info", "settings", "files", "privacy", "sysupdate", "feeds"};
    static final String[] QUICK_NAMES = {"RESEAU", "BLUETOOTH", "APPLIS", "PLAY STORE", "HDMI", "TV EN DIRECT", "SON", "AFFICHAGE", "ECONOMISEUR", "ECRAN NOIR", "REGLAGES", "INFOS", "FREE_TV", "FICHIERS", "VIE PRIVEE", "MAJ SYSTEME", "INFOS & BOURSE"};
    private static final String DEFAULT_QUICK = "net\nbt\nsearch\nstore\ninputs\nlive\naudio\ndisplay\nsaver\nblack\nhub\ninfo";

    private final SharedPreferences p;

    Cfg(Context c) {
        p = c.getSharedPreferences("freetv", Context.MODE_PRIVATE);
    }

    SharedPreferences prefs() {
        return p;
    }

    // ------------------------------------------------------------------ options

    int get(Opt o) {
        return Math.max(0, Math.min(o.vals.length - 1, p.getInt(o.key, o.def)));
    }

    String val(Opt o) {
        return o.vals[get(o)];
    }

    void step(Opt o, int d) {
        int n = o.vals.length;
        set(o, (get(o) + d + n) % n);
    }

    void set(Opt o, int v) {
        p.edit().putInt(o.key, v).apply();
        bump();
    }

    /** Les 20 designs de design-lab/home.html, puis l'accueil classique à tuiles et icônes. */
    private static String[] designNames() {
        String[] out = new String[Home.COUNT + 1];
        for (int i = 0; i < Home.COUNT; i++) {
            out[i] = (i < 9 ? "0" : "") + (i + 1) + " " + Home.NAMES[i];
        }
        out[Home.COUNT] = (Home.COUNT + 1) + " CLASSIQUE (TUILES + ICONES)";
        return out;
    }

    /** -1 = accueil classique, sinon numéro de design (0 à 19). */
    int design() {
        int d = get(DESIGN);
        return d >= Home.COUNT ? -1 : d;
    }

    boolean light() { return get(THEME) == 1; }
    boolean anim() { return get(ANIM) != 1; }
    boolean h24() { return get(CLOCK) == 0; }
    boolean secs() { return get(SECS) == 1; }
    boolean weather() { return get(WEATHER) == 0; }
    boolean news() { return get(NEWS) == 0; }
    boolean bourse() { return get(BOURSE) == 0; }
    boolean sounds() { return get(SOUNDS) == 1; }
    boolean recent() { return get(RECENT) == 0; }
    boolean desc() { return get(DESC) == 0; }
    boolean child() { return get(CHILD) == 1; }
    /** Interdit par défaut : tant que c'est NON, le launcher n'ouvre aucune connexion. */
    boolean net() { return get(NET) == 1; }

    /** Zoom de la tuile qui a le focus. */
    float zoom() {
        return new float[] {1.06f, 1f, 1.03f, 1.10f}[get(ANIM)];
    }

    int animMs() {
        return new int[] {90, 0, 160, 120}[get(ANIM)];
    }

    float fontScale() {
        return new float[] {1f, 1.2f, 1.4f, 0.9f}[get(FONT)];
    }

    float tileScale() {
        return new float[] {1f, 0.8f, 1.25f}[get(TILE)];
    }

    int favCols() {
        return Integer.parseInt(val(FAVCOLS));
    }

    int favRows() {
        return Integer.parseInt(val(FAVROWS));
    }

    /** 0 = automatique. */
    int cols() {
        return get(COLS) == 0 ? 0 : Integer.parseInt(val(COLS));
    }

    /** Alpha du fond des tuiles (255 = opaque). */
    int tileAlpha() {
        return new int[] {255, 191, 128}[get(ALPHA)];
    }

    long saverMs() {
        return new long[] {10, 5, 15, 30, 60, 0}[get(SAVER)] * 60000L;
    }

    String keyAction(Opt o) {
        return ACTION_IDS[Math.min(get(o), ACTION_IDS.length - 1)];
    }

    int ncount() {
        return Integer.parseInt(val(NCOUNT));
    }

    /** Vitesse du défilement en dp par seconde. */
    float speedDp() {
        return new float[] {60f, 35f, 100f}[get(SPEED)];
    }

    long nfreqMs() {
        return new long[] {30, 15, 60}[get(NFREQ)] * 60000L;
    }

    long bfreqMs() {
        return new long[] {15, 5, 60}[get(BFREQ)] * 60000L;
    }

    String newsUrl() {
        return get(SRC) == 0 ? Feeds.PROPUBLICA : p.getString("newsUrl", "").trim();
    }

    void setNewsUrl(String url) {
        p.edit().putString("newsUrl", url.trim()).apply();
        bump();
    }

    // ------------------------------------------------------------------ bourse

    Set<String> watch() {
        return new HashSet<String>(p.getStringSet("watch", DEFAULT_WATCH));
    }

    void setWatch(Set<String> s) {
        p.edit().putStringSet("watch", s).apply();
        bump();
    }

    /** Indices (dans Feeds.SYMS) des symboles suivis, 6 au maximum. */
    List<Integer> watchIdx() {
        Set<String> w = watch();
        List<Integer> out = new ArrayList<Integer>();
        for (int i = 0; i < Feeds.SYMS.length && out.size() < 6; i++) {
            if (w.contains(Feeds.SYMS[i])) {
                out.add(i);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ listes ordonnées

    List<String> list(String key) {
        List<String> out = new ArrayList<String>();
        String s = p.getString(key, "");
        for (String x : s.split("\n")) {
            if (!x.isEmpty()) {
                out.add(x);
            }
        }
        return out;
    }

    void setList(String key, List<String> l) {
        p.edit().putString(key, join(l)).apply();
    }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String x : l) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(x);
        }
        return sb.toString();
    }

    List<String> favs() {
        if (p.getString("favlist", null) == null) {
            List<String> out = new ArrayList<String>();
            Set<String> old = p.getStringSet("favs", null);
            if (old != null) {
                out.addAll(old);
                Collections.sort(out);
            }
            setFavs(out);
            return out;
        }
        return list("favlist");
    }

    void setFavs(List<String> l) {
        setList("favlist", l);
    }

    /** Ordre personnalisé de toutes les applis (tri PERSONNALISE). */
    List<String> order() {
        return list("order");
    }

    void setOrder(List<String> l) {
        setList("order", l);
    }

    /** Dernières applis lancées depuis le launcher, la plus récente en premier. */
    List<String> recents() {
        return list("recents");
    }

    void pushRecent(String pkg) {
        List<String> l = recents();
        l.remove(pkg);
        l.add(0, pkg);
        while (l.size() > 12) {
            l.remove(l.size() - 1);
        }
        setList("recents", l);
        p.edit().putString("lastApp", pkg).apply();
    }

    List<String> quick() {
        String s = p.getString("quick", DEFAULT_QUICK);
        List<String> out = new ArrayList<String>();
        for (String x : s.split("\n")) {
            if (!x.isEmpty()) {
                out.add(x);
            }
        }
        return out;
    }

    void setQuick(List<String> l) {
        p.edit().putString("quick", join(l)).apply();
    }

    Set<String> set(String key) {
        return new HashSet<String>(p.getStringSet(key, new HashSet<String>()));
    }

    void putSet(String key, Set<String> s) {
        p.edit().putStringSet(key, s).apply();
    }

    // ------------------------------------------------------------------ divers

    int rev() {
        return p.getInt("rev", 0);
    }

    void bump() {
        p.edit().putInt("rev", rev() + 1).apply();
    }

    /** Force la prochaine actualisation des infos, des cours et de la météo. */
    void forceRefresh() {
        p.edit().putLong("t_news", 0).putLong("t_quotes", 0).putLong("t_wx", 0).apply();
        bump();
    }

    /** Remet les réglages à zéro ; favoris, applis masquées / verrouillées et code PIN sont conservés. */
    void resetAll() {
        SharedPreferences.Editor e = p.edit();
        for (Opt o : ALL) {
            e.remove(o.key);
        }
        e.remove("watch").remove("newsUrl").remove("c_news").remove("c_links").remove("c_quotes").remove("c_wx").remove("quick");
        e.putLong("t_news", 0).putLong("t_quotes", 0).putLong("t_wx", 0);
        e.apply();
        bump();
    }

    /** Résumé des réglages pour le rapport de diagnostic. */
    String dump() {
        StringBuilder sb = new StringBuilder();
        for (Opt o : ALL) {
            sb.append(o.label).append(" = ").append(val(o)).append('\n');
        }
        return sb.toString();
    }
}
