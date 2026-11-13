package dev.freetv.launcher;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Analyse des autorisations sensibles : qui peut écouter (micro), localiser, lire l'usage,
 * se lancer au démarrage, installer des APK, s'afficher par-dessus les autres...
 * Lecture seule : chaque ligne ouvre la fiche Android de l'appli pour retirer l'autorisation.
 */
public class PrivacyActivity extends Panel {

    private static final int GRANTED = 2; // PackageInfo.REQUESTED_PERMISSION_GRANTED

    private static final String[][] GROUPS = {
        {"MICROPHONE", "android.permission.RECORD_AUDIO"},
        {"LOCALISATION", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION"},
        {"CAMERA", "android.permission.CAMERA"},
        {"CONTACTS ET COMPTES", "android.permission.READ_CONTACTS", "android.permission.GET_ACCOUNTS"},
        {"APPAREILS A PROXIMITE", "android.permission.BLUETOOTH_SCAN", "android.permission.NEARBY_WIFI_DEVICES"},
        {"DONNEES D'UTILISATION", "android.permission.PACKAGE_USAGE_STATS"},
        {"AFFICHAGE PAR-DESSUS LES AUTRES", "android.permission.SYSTEM_ALERT_WINDOW"},
        {"INSTALLATION D'APK (SOURCES INCONNUES)", "android.permission.REQUEST_INSTALL_PACKAGES"},
        {"LANCEMENT AU DEMARRAGE (RALENTIT LE BOOT)", "android.permission.RECEIVE_BOOT_COMPLETED"},
    };

    @Override
    protected String title() {
        return "VIE PRIVEE";
    }

    @Override
    protected boolean needsPin() {
        return Pin.isSet(cfg) && cfg.get(Cfg.PROTECT) == 0;
    }

    @Override
    protected void build() {
        final PackageManager pm = getPackageManager();
        List<PackageInfo> pkgs;
        try {
            pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
        } catch (RuntimeException e) {
            pkgs = new ArrayList<PackageInfo>();
        }
        Collections.sort(pkgs, new Comparator<PackageInfo>() {
            @Override public int compare(PackageInfo a, PackageInfo b) {
                return a.packageName.compareTo(b.packageName);
            }
        });

        section("REGLAGES");
        link("AUTORISATIONS PAR TYPE", new Intent("android.intent.action.MANAGE_PERMISSIONS"), new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        link("MICROPHONE / ASSISTANT", new Intent("android.settings.ASSISTANT_SETTINGS"), new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        link("LOCALISATION", new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        link("DIAGNOSTICS ET UTILISATION", new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        link("IDENTIFIANT PUBLICITAIRE", new Intent("com.google.android.gms.settings.ADS_PRIVACY"), new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        link("ACCES AUX DONNEES D'UTILISATION", new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        note("Pour un audit complet (DNS, ADB, applis espionnes) : onglet SECURITY du tableau de bord PC.");

        boolean showSystem = cfg.prefs().getBoolean("privSys", false);
        action("APPLIS SYSTEME", showSystem ? "AFFICHEES" : "MASQUEES", new Runnable() {
            @Override public void run() {
                cfg.prefs().edit().putBoolean("privSys", !cfg.prefs().getBoolean("privSys", false)).apply();
                render();
            }
        });

        for (String[] g : GROUPS) {
            List<String[]> rows = new ArrayList<String[]>();
            for (PackageInfo pi : pkgs) {
                if (pi.requestedPermissions == null || pi.applicationInfo == null) {
                    continue;
                }
                boolean sys = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (sys && !showSystem) {
                    continue;
                }
                String state = null;
                for (int k = 0; k < pi.requestedPermissions.length; k++) {
                    for (int j = 1; j < g.length; j++) {
                        if (g[j].equals(pi.requestedPermissions[k])) {
                            boolean on = pi.requestedPermissionsFlags != null && (pi.requestedPermissionsFlags[k] & GRANTED) != 0;
                            state = on ? "ACCORDEE" : state == null ? "DEMANDEE" : state;
                        }
                    }
                }
                if (state != null) {
                    CharSequence label = pi.applicationInfo.loadLabel(pm);
                    rows.add(new String[] {pi.packageName, (label == null ? pi.packageName : label.toString()).toUpperCase() + (sys ? " (SYS)" : ""), state});
                }
            }
            section(g[0] + "  [" + rows.size() + "]");
            final boolean install = g[1].equals("android.permission.REQUEST_INSTALL_PACKAGES");
            for (final String[] r : rows) {
                action(r[1], r[2], new Runnable() {
                    @Override public void run() {
                        Uri u = Uri.parse("package:" + r[0]);
                        if (install && Build.VERSION.SDK_INT >= 26) {
                            Ui.open(PrivacyActivity.this, new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, u),
                                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u));
                        } else {
                            Ui.open(PrivacyActivity.this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u));
                        }
                    }
                });
            }
            if (rows.isEmpty()) {
                note("Aucune appli.");
            }
        }
        note("ACCORDEE = autorisation active. DEMANDEE = declaree mais refusee ou accordee a l'usage (Android 6+).");
        note("Applis susceptibles de ralentir le demarrage : section LANCEMENT AU DEMARRAGE ; a desactiver depuis le PC (DEBLOAT).");
    }
}
