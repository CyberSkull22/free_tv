package dev.freetv.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Liste des applis lançables (TV d'abord, puis Android) et leur tri. Sans état : appelable hors du fil UI. */
final class AppList {

    private AppList() {
    }

    /** Toutes les applis lançables sauf FREE_TV, avec dates, version, catégorie et description. */
    @SuppressWarnings("deprecation")
    static List<App> query(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, App> map = new LinkedHashMap<String, App>();
        collect(pm, c.getPackageName(), Intent.CATEGORY_LEANBACK_LAUNCHER, true, map);
        collect(pm, c.getPackageName(), Intent.CATEGORY_LAUNCHER, false, map);
        for (App a : map.values()) {
            try {
                PackageInfo pi = pm.getPackageInfo(a.pkg, 0);
                a.installed = pi.firstInstallTime;
                a.updated = pi.lastUpdateTime;
                a.version = pi.versionName == null ? "" : pi.versionName;
                ApplicationInfo ai = pi.applicationInfo;
                if (Build.VERSION.SDK_INT >= 26) {
                    a.category = ai.category;
                }
                CharSequence d = ai.loadDescription(pm);
                a.desc = d == null ? "" : d.toString().replace('\n', ' ');
            } catch (Exception ignored) {
                // paquet disparu entre-temps
            }
        }
        return new ArrayList<App>(map.values());
    }

    private static void collect(PackageManager pm, String self, String category, boolean tv, Map<String, App> out) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> found;
        try {
            found = pm.queryIntentActivities(i, 0);
        } catch (RuntimeException e) {
            return;
        }
        for (ResolveInfo r : found) {
            if (r.activityInfo == null) {
                continue;
            }
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(self) || out.containsKey(pkg)) {
                continue;
            }
            App a = new App();
            a.pkg = pkg;
            a.cls = r.activityInfo.name;
            a.tv = tv;
            CharSequence label = r.loadLabel(pm);
            a.label = label == null ? pkg : label.toString();
            try {
                Drawable banner = tv ? r.activityInfo.loadBanner(pm) : null;
                if (banner == null && tv) {
                    banner = r.activityInfo.applicationInfo.loadBanner(pm);
                }
                a.banner = banner != null;
                a.art = banner != null ? banner : r.loadIcon(pm);
            } catch (RuntimeException e) {
                a.art = null;
            }
            out.put(pkg, a);
        }
    }

    /** Tri choisi dans les paramètres (TRI) ; à égalité, ordre alphabétique. */
    static Comparator<App> comparator(Cfg cfg) {
        final int sort = cfg.get(Cfg.SORT);
        final Map<String, Integer> pos = new HashMap<String, Integer>();
        if (sort == 4) {
            List<String> order = cfg.order();
            for (int i = 0; i < order.size(); i++) {
                pos.put(order.get(i), i);
            }
        }
        return new Comparator<App>() {
            @Override public int compare(App a, App b) {
                int r = 0;
                if (sort == 1) {
                    r = Long.compare(b.installed, a.installed);
                } else if (sort == 2) {
                    r = Long.compare(b.updated, a.updated);
                } else if (sort == 4) {
                    Integer pa = pos.get(a.pkg);
                    Integer pb = pos.get(b.pkg);
                    r = Integer.compare(pa == null ? Integer.MAX_VALUE : pa, pb == null ? Integer.MAX_VALUE : pb);
                }
                return r != 0 ? r : a.label.compareToIgnoreCase(b.label);
            }
        };
    }

    /** Pour la recherche : sans accents, en minuscules (« Télé » trouve « tele »). */
    static String norm(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }
}
