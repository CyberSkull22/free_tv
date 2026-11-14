package dev.freetv.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Mise en forme des infos et des cours à partir du cache rempli par Feeds (c_news : un titre par ligne ;
 * c_quotes : « SYMBOLE|prix|variation » par ligne). Java pur, sans Android : testé par launcher/test.
 */
final class FeedText {

    private FeedText() {
    }

    /** Au plus max titres non vides du cache. */
    static List<String> titles(String cache, int max) {
        List<String> out = new ArrayList<String>();
        if (cache == null || cache.isEmpty()) {
            return out;
        }
        for (String t : cache.split("\n")) {
            if (out.size() >= max) {
                break;
            }
            if (!t.trim().isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    /** Bandeau d'infos : « * LABEL * titre 1 * titre 2 * », ou CHARGEMENT si le cache est vide. */
    static String newsLine(String cache, String label, int max) {
        List<String> t = titles(cache, max);
        if (t.isEmpty()) {
            return "* " + label + " * CHARGEMENT ...";
        }
        StringBuilder sb = new StringBuilder("* " + label + " *");
        for (String s : t) {
            sb.append(' ').append(s).append(" *");
        }
        return sb.toString();
    }

    /** Lignes de cours valides : {symbole, prix, variation en %}. Les lignes incomplètes sont ignorées. */
    static List<String[]> quotes(String cache) {
        List<String[]> out = new ArrayList<String[]>();
        if (cache == null || cache.isEmpty()) {
            return out;
        }
        for (String line : cache.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length >= 3 && !p[0].isEmpty() && !p[2].isEmpty()) {
                out.add(new String[] {p[0], p[1], p[2]});
            }
        }
        return out;
    }

    /** Variation en nombre (0 si illisible). */
    static double change(String pct) {
        try {
            return Double.parseDouble(pct);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Bandeau de cours : « AAPL 190.1 ▲+1.2% * CAC40 7400 ▼0.4% * », ou CHARGEMENT si le cache est vide. */
    static String quoteLine(String cache) {
        if (cache == null || cache.isEmpty()) {
            return "* BOURSE * CHARGEMENT ...";
        }
        StringBuilder sb = new StringBuilder();
        for (String[] p : quotes(cache)) {
            boolean up = !p[2].startsWith("-");
            sb.append(p[0]).append(' ').append(p[1]).append(' ').append(up ? "▲+" : "▼").append(up ? p[2] : p[2].substring(1)).append("% * ");
        }
        return sb.toString().trim();
    }
}
