package dev.freetv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;

import java.io.File;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Fiche détaillée d'une appli : version, dates, tailles, catégorie, signature, autorisations. */
final class AppDetails {

    private static final String[] SENSITIVE = {
        "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "CAMERA",
        "READ_CONTACTS", "GET_ACCOUNTS", "PACKAGE_USAGE_STATS", "SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES",
        "READ_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE", "READ_PHONE_STATE", "BLUETOOTH_SCAN", "NEARBY_WIFI_DEVICES",
        "BIND_ACCESSIBILITY_SERVICE", "READ_SMS", "READ_CALL_LOG", "WRITE_SETTINGS", "QUERY_ALL_PACKAGES",
    };

    private AppDetails() {
    }

    static boolean sensitive(String perm) {
        for (String s : SENSITIVE) {
            if (perm.endsWith("." + s)) {
                return true;
            }
        }
        return false;
    }

    static String category(int c) {
        switch (c) {
            case ApplicationInfo.CATEGORY_GAME: return "JEUX";
            case ApplicationInfo.CATEGORY_AUDIO: return "MUSIQUE ET AUDIO";
            case ApplicationInfo.CATEGORY_VIDEO: return "VIDEO";
            case ApplicationInfo.CATEGORY_IMAGE: return "PHOTO";
            case ApplicationInfo.CATEGORY_SOCIAL: return "SOCIAL";
            case ApplicationInfo.CATEGORY_NEWS: return "INFOS";
            case ApplicationInfo.CATEGORY_MAPS: return "CARTES";
            case ApplicationInfo.CATEGORY_PRODUCTIVITY: return "OUTILS";
            case 8: return "ACCESSIBILITE";
            default: return "AUTRES";
        }
    }

    @SuppressWarnings("deprecation")
    static String text(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        PackageInfo pi;
        try {
            pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNATURES);
        } catch (Exception e) {
            return "Appli introuvable : " + pkg;
        }
        ApplicationInfo ai = pi.applicationInfo;
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        CharSequence desc = ai.loadDescription(pm);
        if (desc != null && desc.length() > 0) {
            sb.append(desc).append("\n\n");
        }
        sb.append("PAQUET : ").append(pkg).append('\n');
        long code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        sb.append("VERSION : ").append(pi.versionName).append(" (").append(code).append(")\n");
        sb.append("TYPE : ").append((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? "SYSTEME" : "INSTALLEE PAR L'UTILISATEUR")
            .append((ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ? " (MISE A JOUR)" : "").append('\n');
        if (Build.VERSION.SDK_INT >= 26) {
            sb.append("CATEGORIE : ").append(category(ai.category)).append('\n');
        }
        sb.append("INSTALLEE LE : ").append(df.format(new Date(pi.firstInstallTime))).append('\n');
        sb.append("DERNIERE MISE A JOUR : ").append(df.format(new Date(pi.lastUpdateTime))).append('\n');
        String inst = null;
        try {
            inst = pm.getInstallerPackageName(pkg);
        } catch (Exception ignored) {
            // inconnu
        }
        sb.append("SOURCE : ").append(inst == null ? "INCONNUE / ADB / USB" : inst.equals("com.android.vending") ? "PLAY STORE" : inst).append('\n');
        sb.append("ANDROID CIBLE : API ").append(ai.targetSdkVersion).append('\n');
        sb.append("TAILLE DE L'APK : ").append(FilesActivity.size(apkSize(ai))).append('\n');
        sb.append("STOCKAGE UTILISE : ").append(storage(c, ai)).append('\n');
        sb.append("SIGNATAIRE : ").append(signer(pi.signatures)).append('\n');
        if (pi.requestedPermissions != null) {
            sb.append("\nAUTORISATIONS (").append(pi.requestedPermissions.length).append(") :\n");
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                String p = pi.requestedPermissions[i];
                boolean on = pi.requestedPermissionsFlags != null && (pi.requestedPermissionsFlags[i] & 2) != 0;
                sb.append(on ? "[x] " : "[ ] ").append(p.replace("android.permission.", ""))
                    .append(sensitive(p) ? "  <- SENSIBLE" : "").append('\n');
            }
            sb.append("[x] = accordee\n");
        }
        return sb.toString();
    }

    private static long apkSize(ApplicationInfo ai) {
        long n = new File(ai.sourceDir).length();
        if (ai.splitSourceDirs != null) {
            for (String s : ai.splitSourceDirs) {
                n += new File(s).length();
            }
        }
        return n;
    }

    /** Données + cache : demande l'accès aux données d'utilisation (sinon renvoie vers la fiche Android). */
    private static String storage(Context c, ApplicationInfo ai) {
        if (Build.VERSION.SDK_INT < 26) {
            return "VOIR INFOS ANDROID";
        }
        try {
            StorageStatsManager ssm = (StorageStatsManager) c.getSystemService(Context.STORAGE_STATS_SERVICE);
            StorageStats st = ssm.queryStatsForPackage(ai.storageUuid, ai.packageName, Process.myUserHandle());
            return "DONNEES " + FilesActivity.size(st.getDataBytes()) + ", CACHE " + FilesActivity.size(st.getCacheBytes());
        } catch (Exception e) {
            return "VOIR INFOS ANDROID (ou autoriser l'acces aux donnees d'utilisation)";
        }
    }

    private static String signer(Signature[] s) {
        if (s == null || s.length == 0) {
            return "?";
        }
        try {
            String h = Pin.hex(MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray()));
            return h.substring(0, 16).toUpperCase(Locale.ROOT) + "...";
        } catch (Exception e) {
            return "?";
        }
    }

    static void show(final Activity a, final String pkg, String label) {
        new AlertDialog.Builder(a)
            .setTitle(label)
            .setMessage(text(a, pkg))
            .setPositiveButton("FERMER", null)
            .setNeutralButton("INFOS ANDROID", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    Ui.open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
                }
            })
            .show();
    }
}
