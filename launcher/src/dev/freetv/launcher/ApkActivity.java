package dev.freetv.launcher;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.EditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Installation d'un APK depuis une clé USB (ou tout fichier choisi) avec contrôles avant installation :
 * empreinte SHA-256 du fichier (à comparer avec celle publiée par l'auteur), certificat du signataire,
 * cohérence avec l'appli déjà installée (même signataire, pas de retour en arrière de version),
 * compatibilité Android, autorisations demandées. L'installation passe par l'installateur Android,
 * qui demande toujours une confirmation ; en cas d'échec l'ancienne version reste en place.
 * Sert aussi à mettre à jour le launcher FREE_TV lui-même (même signataire obligatoire).
 */
public class ApkActivity extends Panel {

    private static final String RESULT = "dev.freetv.launcher.INSTALL_RESULT";

    private File apk;
    private PackageInfo info;
    private PackageInfo current;
    private String sha;
    private String signer;
    private String currentSigner;
    private String expected;
    private String error;
    private String status;
    private boolean busy = true;
    private BroadcastReceiver receiver;

    @Override
    protected String title() {
        return "INSTALLER UN APK";
    }

    @Override
    protected boolean needsPin() {
        return Pin.isSet(cfg) && cfg.get(Cfg.PROTECT) == 0;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                onResult(i);
            }
        };
        IntentFilter f = new IntentFilter(RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, f, 4 /* Context.RECEIVER_NOT_EXPORTED */);
        } else {
            registerReceiver(receiver, f);
        }
        new Thread(new Runnable() {
            @Override public void run() {
                analyse();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (!isFinishing() && isReady()) {
                            render();
                        }
                    }
                });
            }
        }, "freetv-apk").start();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(receiver);
        } catch (RuntimeException ignored) {
            // déjà fait
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------ analyse

    @SuppressWarnings("deprecation")
    private void analyse() {
        try {
            apk = new File(getCacheDir(), "incoming.apk");
            InputStream in;
            String path = getIntent().getStringExtra(FilesActivity.PATH);
            Uri u = getIntent().getData();
            if (path != null) {
                in = new FileInputStream(path);
            } else if (u != null) {
                in = getContentResolver().openInputStream(u);
            } else {
                throw new IllegalArgumentException("aucun fichier");
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            OutputStream out = new FileOutputStream(apk);
            try {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                    md.update(b, 0, n);
                }
            } finally {
                in.close();
                out.close();
            }
            sha = Pin.hex(md.digest());
            PackageManager pm = getPackageManager();
            info = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNATURES);
            if (info == null) {
                throw new IllegalArgumentException("ce n'est pas un APK valide (archive illisible ou corrompue)");
            }
            info.applicationInfo.sourceDir = apk.getAbsolutePath();
            info.applicationInfo.publicSourceDir = apk.getAbsolutePath();
            signer = certSha(info.signatures);
            try {
                current = pm.getPackageInfo(info.packageName, PackageManager.GET_SIGNATURES);
                currentSigner = certSha(current.signatures);
            } catch (PackageManager.NameNotFoundException e) {
                current = null;
            }
            Diag.log(this, "APK ANALYSE " + info.packageName + " " + info.versionName + " sha256=" + sha);
        } catch (Exception e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
            Diag.log(this, "APK ILLISIBLE : " + error);
        }
    }

    private static String certSha(Signature[] sigs) {
        if (sigs == null || sigs.length == 0) {
            return null;
        }
        try {
            return Pin.hex(MessageDigest.getInstance("SHA-256").digest(sigs[0].toByteArray()));
        } catch (Exception e) {
            return null;
        }
    }

    private static String pretty(String hex) {
        if (hex == null) {
            return "AUCUNE (APK NON SIGNE)";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hex.length(); i += 2) {
            sb.append(i == 0 ? "" : ":").append(hex.substring(i, Math.min(hex.length(), i + 2)));
        }
        return sb.toString().toUpperCase(Locale.ROOT);
    }

    @SuppressWarnings("deprecation")
    private long code(PackageInfo p) {
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    // ------------------------------------------------------------------ écran

    @Override
    protected void build() {
        if (busy) {
            note("ANALYSE DU FICHIER EN COURS...");
            return;
        }
        if (error != null) {
            section("ERREUR");
            note(error);
            return;
        }
        PackageManager pm = getPackageManager();
        boolean self = info.packageName.equals(getPackageName());
        CharSequence label = info.applicationInfo.loadLabel(pm);

        section(self ? "MISE A JOUR DU LAUNCHER FREE_TV" : "APPLICATION");
        info("NOM", label == null ? "?" : label.toString().toUpperCase(Locale.ROOT));
        info("PAQUET", info.packageName);
        info("VERSION DU FICHIER", info.versionName + " (" + code(info) + ")");
        info("VERSION INSTALLEE", current == null ? "AUCUNE (NOUVELLE APPLI)" : current.versionName + " (" + code(current) + ")");
        info("TAILLE", FilesActivity.size(apk.length()));
        if (Build.VERSION.SDK_INT >= 24) {
            info("ANDROID MINIMUM", "API " + info.applicationInfo.minSdkVersion + (info.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT ? "  (TROP RECENT POUR CETTE TV)" : "  (OK)"));
        }

        section("INTEGRITE ET PROVENANCE");
        info("SHA-256 DU FICHIER", sha);
        if (expected != null) {
            info("EMPREINTE ATTENDUE", expected.equalsIgnoreCase(sha) ? "IDENTIQUE : FICHIER INTACT" : "DIFFERENTE : FICHIER MODIFIE OU CORROMPU");
        }
        action("COMPARER AVEC L'EMPREINTE PUBLIEE", ">", new Runnable() {
            @Override public void run() {
                askExpected();
            }
        });
        info("SIGNATAIRE (SHA-256)", pretty(signer));
        String verdict = verdict();
        info("VERIFICATION", verdict);

        if (info.requestedPermissions != null) {
            section("AUTORISATIONS DEMANDEES  [" + info.requestedPermissions.length + "]");
            for (String p : info.requestedPermissions) {
                info(p.replace("android.permission.", ""), AppDetails.sensitive(p) ? "SENSIBLE" : "");
            }
        }

        section("INSTALLATION");
        if (status != null) {
            info("ETAT", status);
        }
        final boolean blocked = verdict.startsWith("REFUS");
        action(blocked ? "INSTALLATION BLOQUEE" : "INSTALLER", blocked ? "" : ">", new Runnable() {
            @Override public void run() {
                if (!blocked) {
                    confirm();
                }
            }
        });
        note("Android demande toujours une confirmation. En cas d'echec, l'ancienne version reste installee.");
        if (self) {
            note("Les reglages, favoris et code PIN du launcher sont conserves (meme cle de signature obligatoire).");
        }
    }

    private String verdict() {
        if (signer == null) {
            return "REFUSE : APK NON SIGNE";
        }
        if (Build.VERSION.SDK_INT >= 24 && info.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
            return "REFUSE : ANDROID TROP ANCIEN";
        }
        if (expected != null && !expected.equalsIgnoreCase(sha)) {
            return "REFUSE : EMPREINTE DIFFERENTE";
        }
        if (current != null) {
            if (currentSigner != null && !currentSigner.equals(signer)) {
                return "REFUSE : SIGNATAIRE DIFFERENT DE L'APPLI INSTALLEE (FAUX FICHIER ?)";
            }
            if (code(info) < code(current)) {
                return "ATTENTION : VERSION PLUS ANCIENNE (ANDROID REFUSERA)";
            }
            return "OK : MISE A JOUR, MEME SIGNATAIRE";
        }
        return "OK : NOUVELLE APPLI (VERIFIE L'EMPREINTE AUPRES DE L'AUTEUR)";
    }

    private void askExpected() {
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setHint("64 caracteres hexadecimaux");
        new AlertDialog.Builder(this)
            .setTitle("EMPREINTE SHA-256 PUBLIEE")
            .setView(in)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    String s = in.getText().toString().replaceAll("[^0-9a-fA-F]", "");
                    expected = s.isEmpty() ? null : s.toLowerCase(Locale.ROOT);
                    render();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }

    private void confirm() {
        new AlertDialog.Builder(this)
            .setTitle("INSTALLER " + info.packageName + " ?")
            .setMessage("Version " + info.versionName + "\nSHA-256 " + sha.substring(0, 16) + "...")
            .setPositiveButton("INSTALLER", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    install();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }

    // ------------------------------------------------------------------ installation

    private void install() {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Ui.toast(this, "AUTORISE FREE_TV A INSTALLER DES APPLIS, PUIS REVIENS");
            Ui.open(this, new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())),
                new Intent(Settings.ACTION_SECURITY_SETTINGS));
            return;
        }
        status = "INSTALLATION...";
        render();
        try {
            PackageInstaller pi = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(info.packageName);
            p.setSize(apk.length());
            int id = pi.createSession(p);
            PackageInstaller.Session s = pi.openSession(id);
            OutputStream out = s.openWrite("base.apk", 0, apk.length());
            InputStream in = new FileInputStream(apk);
            try {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                }
                s.fsync(out);
            } finally {
                in.close();
                out.close();
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
            PendingIntent cb = PendingIntent.getBroadcast(this, id, new Intent(RESULT).setPackage(getPackageName()), flags);
            s.commit(cb.getIntentSender());
            s.close();
            Diag.log(this, "INSTALLATION LANCEE " + info.packageName + " " + info.versionName);
        } catch (Exception e) {
            status = "ECHEC : " + e.getMessage();
            Diag.log(this, "INSTALLATION ECHEC " + info.packageName + " : " + e);
            render();
        }
    }

    @SuppressWarnings("deprecation")
    private void onResult(Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return;
        }
        if (st == PackageInstaller.STATUS_SUCCESS) {
            status = "INSTALLEE";
            Diag.log(this, "INSTALLATION OK " + info.packageName);
            //noinspection ResultOfMethodCallIgnored
            apk.delete();
        } else {
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            status = "ECHEC (" + st + ") " + (msg == null ? "" : msg) + " : L'ANCIENNE VERSION RESTE EN PLACE";
            Diag.log(this, "INSTALLATION ECHEC " + info.packageName + " : " + status);
        }
        render();
    }
}
