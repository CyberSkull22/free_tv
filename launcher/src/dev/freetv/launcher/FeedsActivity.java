package dev.freetv.launcher;

import android.content.Intent;
import android.net.Uri;

/**
 * INFOS ET BOURSE : les titres du flux (ProPublica par défaut) et les cours suivis, en liste.
 * OK sur un titre ouvre l'article dans le navigateur ; OK sur un cours ouvre sa page de marché
 * (Yahoo Finance : graphique, historique, chiffres du jour). Rien n'est chargé ici : on lit le cache
 * rempli par Feeds, et seule une demande explicite ouvre une page web.
 */
public class FeedsActivity extends Panel {

    @Override
    protected String title() {
        return "INFOS ET BOURSE";
    }

    @Override
    protected void build() {
        if (!cfg.net()) {
            note("INTERNET = NON : ni titres ni cours. A activer dans PARAMETRES FREE_TV > INTERNET.");
            return;
        }
        boolean propublica = cfg.get(Cfg.SRC) == 0;

        section(propublica ? "INFOS - PROPUBLICA" : "INFOS - FLUX RSS");
        String c = cfg.prefs().getString("c_news", "");
        if (!cfg.news()) {
            note("Bandeau d'infos desactive dans les parametres.");
        } else if (c.isEmpty()) {
            note("CHARGEMENT ... reviens dans un instant.");
        } else {
            String[] titles = c.split("\n");
            String[] links = cfg.prefs().getString("c_links", "").split("\n", -1);
            String home = propublica ? "https://www.propublica.org/" : "";
            for (int i = 0; i < titles.length && i < cfg.ncount(); i++) {
                String link = i < links.length ? Feeds.safeUrl(links[i]) : "";
                final String url = link.isEmpty() ? home : link;
                action(titles[i], url.isEmpty() ? "-" : "LIRE >", url.isEmpty() ? null : web(url));
            }
            note("OK = ouvrir l'article dans le navigateur de la TV.");
        }

        section("BOURSE");
        String q = cfg.prefs().getString("c_quotes", "");
        if (!cfg.bourse() || cfg.watchIdx().isEmpty()) {
            note("Mini-bandeau bourse desactive ou aucun symbole suivi.");
        } else if (q.isEmpty()) {
            note("CHARGEMENT ... reviens dans un instant.");
        } else {
            for (String line : q.split("\n")) {
                String[] p = line.split("\\|");
                if (p.length < 3) {
                    continue;
                }
                boolean up = !p[2].startsWith("-");
                String val = p[1] + "  " + (up ? "▲+" + p[2] : "▼" + p[2].substring(1)) + "%";
                String url = Feeds.marketUrl(p[0]);
                action(p[0], val, url == null ? null : web(url));
            }
            note("OK = donnees de marche (graphique, historique) sur Yahoo Finance.");
        }
        action("TOUS LES MARCHES", ">", web("https://finance.yahoo.com/markets/"));
    }

    private Runnable web(final String url) {
        return new Runnable() {
            @Override public void run() {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
                Ui.open(FeedsActivity.this, i);
            }
        };
    }
}
