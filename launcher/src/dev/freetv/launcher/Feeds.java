package dev.freetv.launcher;

import android.content.SharedPreferences;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Seul fichier qui touche au réseau. Il ne s'exécute que si le réglage INTERNET est sur OUI.
 * Sources, toutes gratuites et sans clé : un flux RSS (ProPublica par défaut),
 * l'endpoint public de graphiques de Yahoo Finance (cours, non officiel : il peut changer ;
 * secours CoinGecko pour BTC / ETH et Frankfurter, taux BCE, pour EUR/USD)
 * et Open-Meteo (météo, open source).
 * Rien d'autre ne sort : ni liste d'applis, ni identifiant, ni réglage.
 */
final class Feeds {

    static final String PROPUBLICA = "https://www.propublica.org/feeds/propublica/main";
    static final String[] SYMS = {"AAPL", "MSFT", "CAC40", "BTC", "EUR/USD", "OR", "NVDA", "TSLA", "ETH", "S&P500", "DAX", "PETROLE"};
    private static final String[] YAHOO = {"AAPL", "MSFT", "^FCHI", "BTC-USD", "EURUSD=X", "GC=F", "NVDA", "TSLA", "ETH-USD", "^GSPC", "^GDAXI", "CL=F"};
    static final String[] CITIES = {"PARIS", "LYON", "MARSEILLE", "BRUXELLES", "GENEVE", "MONTREAL"};
    private static final double[] LAT = {48.85, 45.76, 43.30, 50.85, 46.20, 45.50};
    private static final double[] LON = {2.35, 4.84, 5.37, 4.35, 6.14, -73.57};
    private static final String UA = "Mozilla/5.0 (Linux; Android 11; TV) FREE_TV/1.0";

    private Feeds() {
    }

    // ------------------------------------------------------------------ orchestration

    /** À appeler hors du thread principal. Renvoie true si une donnée affichée a changé. */
    static boolean refresh(Cfg cfg, boolean force) {
        if (!cfg.net()) {
            return false;
        }
        SharedPreferences p = cfg.prefs();
        long now = System.currentTimeMillis();
        boolean changed = false;

        String url = cfg.newsUrl();
        if (cfg.news() && url.startsWith("https://")
            && (force || now - p.getLong("t_news", 0) > cfg.nfreqMs() || !url.equals(p.getString("u_news", ""))
                || !p.contains("c_links"))) { // cache d'avant les liens d'articles : on le complète
            try {
                List<String> links = new ArrayList<String>();
                List<String> t = news(url, 10, links);
                p.edit().putString("c_news", join(t)).putString("c_links", join(links))
                    .putString("u_news", url).putLong("t_news", now).apply();
                changed = true;
            } catch (Exception e) {
                p.edit().putLong("t_news", now - cfg.nfreqMs() + 120000L).apply(); // nouvel essai dans 2 min
            }
        }

        List<Integer> idx = cfg.watchIdx();
        String key = idx.toString();
        if (cfg.bourse() && !idx.isEmpty()
            && (force || now - p.getLong("t_quotes", 0) > cfg.bfreqMs() || !key.equals(p.getString("u_quotes", "")))) {
            List<String> lines = new ArrayList<String>();
            for (int i : idx) {
                try {
                    lines.add(quote(i));
                } catch (Exception ignored) {
                    // un symbole en échec n'empêche pas les autres
                }
            }
            if (lines.isEmpty()) {
                p.edit().putLong("t_quotes", now - cfg.bfreqMs() + 120000L).apply();
            } else {
                p.edit().putString("c_quotes", join(lines)).putString("u_quotes", key).putLong("t_quotes", now).apply();
                changed = true;
            }
        }

        String city = String.valueOf(cfg.get(Cfg.CITY));
        if (cfg.weather()
            && (force || now - p.getLong("t_wx", 0) > 1800000L || !city.equals(p.getString("u_wx", "")))) {
            try {
                p.edit().putString("c_wx", weather(cfg.get(Cfg.CITY))).putString("u_wx", city).putLong("t_wx", now).apply();
                changed = true;
            } catch (Exception e) {
                p.edit().putLong("t_wx", now - 1800000L + 120000L).apply();
            }
        }
        return changed;
    }

    // ------------------------------------------------------------------ sources

    /**
     * Titres du flux (RSS « item » ou Atom « entry »). links reçoit, dans le même ordre, le lien de
     * chaque article (vide s'il manque ou n'est pas en http(s)) : il n'est ouvert que sur demande.
     */
    static List<String> news(String url, int max, List<String> links) throws Exception {
        String xml = http(url);
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new StringReader(xml));
        List<String> out = new ArrayList<String>();
        boolean inItem = false;
        String title = null;
        String link = "";
        for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT && out.size() < max; ev = x.next()) {
            if (ev == XmlPullParser.START_TAG) {
                String n = x.getName();
                if ("item".equals(n) || "entry".equals(n)) {
                    inItem = true;
                    title = null;
                    link = "";
                } else if (inItem && "title".equals(n)) {
                    title = x.nextText().replace('\n', ' ').trim();
                } else if (inItem && "link".equals(n) && link.isEmpty()) {
                    String href = x.getAttributeValue(null, "href"); // Atom
                    String rel = x.getAttributeValue(null, "rel");
                    if (href != null) {
                        if (rel == null || "alternate".equals(rel)) {
                            link = safeUrl(href);
                        }
                    } else {
                        link = safeUrl(x.nextText()); // RSS
                    }
                }
            } else if (ev == XmlPullParser.END_TAG && ("item".equals(x.getName()) || "entry".equals(x.getName()))) {
                if (inItem && title != null && !title.isEmpty()) {
                    out.add(title);
                    if (links != null) {
                        links.add(link);
                    }
                }
                inItem = false;
            }
        }
        if (out.isEmpty()) {
            throw new IOException("flux vide");
        }
        return out;
    }

    /** Lien d'article accepté seulement en http(s), sans retour à la ligne ; sinon chaîne vide. */
    static String safeUrl(String u) {
        if (u == null) {
            return "";
        }
        u = u.trim();
        String l = u.toLowerCase(Locale.ROOT);
        if (!(l.startsWith("https://") || l.startsWith("http://")) || u.indexOf('\n') >= 0 || u.indexOf(' ') >= 0) {
            return "";
        }
        return u;
    }

    /** Page de marché (Yahoo Finance) d'un symbole affiché ; null si inconnu. */
    static String marketUrl(String sym) {
        for (int i = 0; i < SYMS.length; i++) {
            if (SYMS[i].equals(sym)) {
                try {
                    return "https://finance.yahoo.com/quote/" + java.net.URLEncoder.encode(YAHOO[i], "UTF-8") + "/";
                } catch (java.io.UnsupportedEncodingException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** Renvoie « SYMBOLE|prix|variation en % » (variation depuis la clôture précédente). */
    static String quote(int i) throws Exception {
        try {
            return yahoo(i);
        } catch (Exception e) {
            // Yahoo a changé ou refuse : secours sans clé pour les symboles qui en ont un.
            String url = fallbackUrl(i, System.currentTimeMillis());
            if (url == null) {
                throw e;
            }
            return fallback(i, http(url));
        }
    }

    private static String yahoo(int i) throws Exception {
        String body = http("https://query1.finance.yahoo.com/v8/finance/chart/"
            + java.net.URLEncoder.encode(YAHOO[i], "UTF-8") + "?range=1d&interval=1d");
        JSONArray res = new JSONObject(body).getJSONObject("chart").getJSONArray("result");
        JSONObject meta = res.getJSONObject(0).getJSONObject("meta");
        double price = meta.getDouble("regularMarketPrice");
        double prev = meta.optDouble("chartPreviousClose", price);
        return line(i, price, prev == 0 ? 0 : (price - prev) / prev * 100.0);
    }

    /** « SYMBOLE|prix|variation » : le format du cache c_quotes (lu par FeedText). */
    static String line(int i, double price, double pct) {
        return SYMS[i] + "|" + fmt(price) + "|" + String.format(Locale.ROOT, "%.1f", pct);
    }

    /**
     * Source de secours (gratuite, sans clé) si Yahoo échoue, ou null s'il n'y en a pas :
     * CoinGecko pour BTC / ETH (variation sur 24 h), Frankfurter (taux BCE) pour EUR/USD
     * (variation depuis le jour ouvré précédent). Actions et indices : pas de source libre fiable.
     */
    static String fallbackUrl(int i, long now) {
        String s = SYMS[i];
        if ("BTC".equals(s) || "ETH".equals(s)) {
            return "https://api.coingecko.com/api/v3/simple/price?ids=" + ("BTC".equals(s) ? "bitcoin" : "ethereum")
                + "&vs_currencies=usd&include_24hr_change=true";
        }
        if ("EUR/USD".equals(s)) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            return "https://api.frankfurter.dev/v1/" + f.format(new java.util.Date(now - 10L * 24 * 3600 * 1000))
                + "..?base=EUR&symbols=USD";
        }
        return null;
    }

    private static String fallback(int i, String body) throws Exception {
        JSONObject o = new JSONObject(body);
        if ("EUR/USD".equals(SYMS[i])) {
            JSONObject rates = o.getJSONObject("rates");
            List<String> days = new ArrayList<String>();
            for (java.util.Iterator<String> it = rates.keys(); it.hasNext();) {
                days.add(it.next());
            }
            java.util.Collections.sort(days); // dates ISO : l'ordre alphabétique est l'ordre chronologique
            double last = rates.getJSONObject(days.get(days.size() - 1)).getDouble("USD");
            double prev = days.size() > 1 ? rates.getJSONObject(days.get(days.size() - 2)).getDouble("USD") : last;
            return line(i, last, prev == 0 ? 0 : (last - prev) / prev * 100.0);
        }
        JSONObject coin = o.getJSONObject("BTC".equals(SYMS[i]) ? "bitcoin" : "ethereum");
        return line(i, coin.getDouble("usd"), coin.optDouble("usd_24h_change", 0));
    }

    static String weather(int city) throws Exception {
        String body = http("https://api.open-meteo.com/v1/forecast?latitude=" + LAT[city] + "&longitude=" + LON[city]
            + "&current=temperature_2m");
        double t = new JSONObject(body).getJSONObject("current").getDouble("temperature_2m");
        return String.valueOf(Math.round(t));
    }

    // ------------------------------------------------------------------ utilitaires

    static String fmt(double v) {
        if (v >= 1000) {
            return String.format(Locale.ROOT, "%,.0f", v).replace(',', ' ');
        }
        return String.format(Locale.ROOT, v >= 10 ? "%.2f" : "%.3f", v);
    }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(s);
        }
        return sb.toString();
    }

    private static String http(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/xml,application/json,*/*");
            if (c.getResponseCode() != 200) {
                throw new IOException("HTTP " + c.getResponseCode());
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 2 * 1024 * 1024) {
                    throw new IOException("réponse trop grosse");
                }
            }
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
