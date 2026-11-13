package dev.freetv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Journal de diagnostic local (filesDir/diag.log, 64 Ko max) et garde-fou contre les boucles de plantage :
 * 3 plantages du launcher en 5 minutes => MODE SANS ECHEC (pas de réseau, pas de démarrage auto, fond uni).
 * Rien ne quitte la TV : le rapport est un simple fichier texte à récupérer par USB ou ADB.
 */
final class Diag {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final long MAX = 64 * 1024;
    private static final long WINDOW = 5 * 60000L;

    private Diag() {
    }

    static File file(Context c) {
        return new File(c.getFilesDir(), "diag.log");
    }

    static synchronized void log(Context c, String msg) {
        try {
            File f = file(c);
            if (f.length() > MAX) {
                String keep = read(f);
                keep = keep.substring(keep.length() / 2);
                write(f, keep, false);
            }
            String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date()) + "  " + msg + "\n";
            write(f, line, true);
        } catch (Exception ignored) {
            // le journal ne doit jamais faire planter le launcher
        }
    }

    static String tail(Context c, int maxChars) {
        try {
            String s = read(file(c));
            return s.length() > maxChars ? s.substring(s.length() - maxChars) : s;
        } catch (Exception e) {
            return "";
        }
    }

    static void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
        prefs(c).edit().remove("crashes").remove("opens").apply();
    }

    static String stack(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        return s.length() > 4000 ? s.substring(0, 4000) : s;
    }

    // ------------------------------------------------------------------ plantages / mode sans échec

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("freetv", Context.MODE_PRIVATE);
    }

    private static List<Long> crashes(Context c) {
        List<Long> out = new ArrayList<Long>();
        long now = System.currentTimeMillis();
        for (String x : prefs(c).getString("crashes", "").split(",")) {
            try {
                long t = Long.parseLong(x.trim());
                if (now - t < WINDOW) {
                    out.add(t);
                }
            } catch (NumberFormatException ignored) {
                // vide
            }
        }
        return out;
    }

    /** Appelé par le gestionnaire d'exceptions : écriture synchrone (le processus va mourir). */
    static void noteCrash(Context c, Throwable t) {
        log(c, "PLANTAGE DU LAUNCHER\n" + stack(t));
        List<Long> l = crashes(c);
        l.add(System.currentTimeMillis());
        StringBuilder sb = new StringBuilder();
        for (Long x : l) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(x);
        }
        SharedPreferences p = prefs(c);
        p.edit().putString("crashes", sb.toString()).putInt("crashTotal", p.getInt("crashTotal", 0) + 1).commit();
    }

    static boolean safeMode(Context c) {
        return crashes(c).size() >= 3;
    }

    static void leaveSafeMode(Context c) {
        prefs(c).edit().remove("crashes").apply();
        log(c, "SORTIE DU MODE SANS ECHEC");
    }

    static int crashTotal(Context c) {
        return prefs(c).getInt("crashTotal", 0);
    }

    // ------------------------------------------------------------------ délais d'ouverture

    static void noteOpen(Context c, String pkg, long ms) {
        SharedPreferences p = prefs(c);
        String s = pkg + " " + ms + " ms\n" + p.getString("opens", "");
        String[] l = s.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.length && i < 8; i++) {
            sb.append(l[i]).append('\n');
        }
        p.edit().putString("opens", sb.toString()).apply();
        if (ms > 3000) {
            log(c, "OUVERTURE LENTE " + pkg + " : " + ms + " ms");
        }
    }

    static String opens(Context c) {
        return prefs(c).getString("opens", "").trim();
    }

    // ------------------------------------------------------------------ rapport

    static String report(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("RAPPORT DE DIAGNOSTIC FREE_TV\n");
        sb.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date())).append("\n\n");
        sb.append("LAUNCHER ").append(Version.NAME).append(" (").append(Version.CODE).append(")\n");
        sb.append("Mode sans echec : ").append(safeMode(c) ? "OUI" : "NON").append(" / plantages total : ").append(crashTotal(c)).append("\n\n");
        for (String[] kv : SysInfo.device(c)) {
            sb.append(kv[0]).append(" : ").append(kv[1]).append('\n');
        }
        sb.append('\n');
        for (String[] kv : SysInfo.memory(c)) {
            sb.append(kv[0]).append(" : ").append(kv[1]).append('\n');
        }
        sb.append('\n');
        for (String[] kv : SysInfo.display(c)) {
            sb.append(kv[0]).append(" : ").append(kv[1]).append('\n');
        }
        sb.append('\n');
        for (String[] kv : SysInfo.network(c)) {
            sb.append(kv[0]).append(" : ").append(kv[1]).append('\n');
        }
        sb.append("\nREGLAGES\n").append(new Cfg(c).dump());
        sb.append("\nOUVERTURES RECENTES\n").append(opens(c)).append('\n');
        sb.append("\nJOURNAL\n").append(tail(c, 24000));
        return sb.toString();
    }

    /**
     * Écrit le rapport dans le dossier de l'appli sur le stockage partagé
     * (Android/data/dev.freetv.launcher/files/), récupérable par ADB : adb pull <chemin>.
     */
    static File export(Context c) throws Exception {
        File dir = c.getExternalFilesDir(null);
        if (dir == null) {
            dir = c.getFilesDir();
        }
        File f = new File(dir, "freetv-diag-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
        write(f, report(c), false);
        return f;
    }

    // ------------------------------------------------------------------ fichiers

    static String read(File f) throws Exception {
        if (!f.exists()) {
            return "";
        }
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[(int) Math.min(f.length(), 4 * MAX)];
            int n = 0;
            int r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) {
                n += r;
            }
            return new String(b, 0, n, UTF8);
        } finally {
            in.close();
        }
    }

    static void write(File f, String s, boolean append) throws Exception {
        FileOutputStream out = new FileOutputStream(f, append);
        try {
            out.write(s.getBytes(UTF8));
        } finally {
            out.close();
        }
    }

    static String sdk() {
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
    }
}
