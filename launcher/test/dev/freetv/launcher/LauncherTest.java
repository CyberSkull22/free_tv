package dev.freetv.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests du launcher sur la JVM du PC, sans TV ni émulateur : seulement le code Java pur
 * (texte des bandeaux, filtrage des liens, adresses des sources). Le code qui appelle Android
 * planterait ici (« Stub! ») : il se vérifie sur la TV.
 * Lancer : npm run test:launcher (tools/test-launcher.js).
 */
public final class LauncherTest {

    private static int run;
    private static final List<String> FAILED = new ArrayList<String>();

    private LauncherTest() {
    }

    private static void eq(String what, Object want, Object got) {
        run++;
        if (want == null ? got != null : !want.equals(got)) {
            FAILED.add(what + "\n      attendu : " + want + "\n      obtenu  : " + got);
        }
    }

    private static void ok(String what, boolean cond) {
        eq(what, Boolean.TRUE, cond);
    }

    public static void main(String[] args) {
        feedText();
        links();
        sources();
        search();
        for (String f : FAILED) {
            System.out.println("ECHEC  " + f);
        }
        System.out.println((run - FAILED.size()) + "/" + run + " verifications OK");
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    private static void feedText() {
        eq("titres : au plus max, lignes vides ignorées", "[A, B]", FeedText.titles("A\n\nB\nC", 2).toString());
        eq("titres : cache vide", 0, FeedText.titles("", 5).size());
        eq("titres : cache absent", 0, FeedText.titles(null, 5).size());
        eq("bandeau infos : chargement", "* FLUX * CHARGEMENT ...", FeedText.newsLine("", "FLUX", 5));
        eq("bandeau infos : titres", "* PROPUBLICA * Un * Deux *", FeedText.newsLine("Un\nDeux\nTrois", "PROPUBLICA", 2));

        List<String[]> q = FeedText.quotes("AAPL|190.10|1.2\ncassé\nBTC|65 326|-4.9\nX||\n");
        eq("cours : lignes incomplètes ignorées", 2, q.size());
        eq("cours : symbole", "BTC", q.get(1)[0]);
        eq("variation lue", -4.9, FeedText.change("-4.9"));
        eq("variation illisible = 0", 0.0, FeedText.change("n/a"));
        eq("bandeau bourse", "AAPL 190.10 ▲+1.2% * BTC 65 326 ▼4.9% *", FeedText.quoteLine("AAPL|190.10|1.2\nBTC|65 326|-4.9"));
        eq("bandeau bourse : chargement", "* BOURSE * CHARGEMENT ...", FeedText.quoteLine(""));
    }

    private static void links() {
        eq("lien https gardé", "https://example.org/a?b=1", Feeds.safeUrl("  https://example.org/a?b=1 "));
        eq("lien http gardé", "http://example.org/", Feeds.safeUrl("http://example.org/"));
        eq("lien HTTPS en majuscules gardé", "HTTPS://EXAMPLE.ORG/", Feeds.safeUrl("HTTPS://EXAMPLE.ORG/"));
        eq("javascript: refusé", "", Feeds.safeUrl("javascript:alert(1)"));
        eq("intent: refusé", "", Feeds.safeUrl("intent://scan/#Intent;scheme=zxing;end"));
        eq("file: refusé", "", Feeds.safeUrl("file:///sdcard/x"));
        eq("espace refusé", "", Feeds.safeUrl("https://a.org/x y"));
        eq("retour à la ligne refusé", "", Feeds.safeUrl("https://a.org/\nhttps://b.org"));
        eq("lien absent", "", Feeds.safeUrl(null));
    }

    private static void sources() {
        eq("page de marché", "https://finance.yahoo.com/quote/AAPL/", Feeds.marketUrl("AAPL"));
        eq("page de marché : symbole encodé", "https://finance.yahoo.com/quote/%5EFCHI/", Feeds.marketUrl("CAC40"));
        eq("page de marché : inconnu", null, Feeds.marketUrl("XYZ"));

        long now = 1794614400000L; // 2026-11-14T00:00:00Z
        eq("secours BTC", "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd&include_24hr_change=true",
            Feeds.fallbackUrl(index("BTC"), now));
        ok("secours ETH", Feeds.fallbackUrl(index("ETH"), now).contains("ids=ethereum"));
        eq("secours EUR/USD : 10 jours de taux BCE", "https://api.frankfurter.dev/v1/2026-11-04..?base=EUR&symbols=USD",
            Feeds.fallbackUrl(index("EUR/USD"), now));
        eq("pas de secours pour une action", null, Feeds.fallbackUrl(index("AAPL"), now));
        eq("pas de secours pour un indice", null, Feeds.fallbackUrl(index("CAC40"), now));

        eq("format : grand nombre", "65 326", Feeds.fmt(65326.4));
        eq("format : moyen", "190.10", Feeds.fmt(190.1));
        eq("format : petit", "1.105", Feeds.fmt(1.1052));
        eq("ligne de cache", "EUR/USD|1.105|-0.3", Feeds.line(index("EUR/USD"), 1.1052, -0.26));
        // La ligne produite doit être relue telle quelle par les bandeaux.
        eq("cache relu par FeedText", "EUR/USD 1.105 ▼0.3% *", FeedText.quoteLine(Feeds.line(index("EUR/USD"), 1.1052, -0.26)));
    }

    private static void search() {
        eq("recherche sans accents", "tele france", AppList.norm("Télé FRANCE"));
        eq("recherche : cédille", "francais", AppList.norm("Français"));
    }

    private static int index(String sym) {
        for (int i = 0; i < Feeds.SYMS.length; i++) {
            if (Feeds.SYMS[i].equals(sym)) {
                return i;
            }
        }
        throw new IllegalArgumentException(sym);
    }
}
