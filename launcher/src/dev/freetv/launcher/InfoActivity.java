package dev.freetv.launcher;

import android.app.AlertDialog;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;
import java.util.List;

/**
 * Infos système dans le launcher (ce que le PC affichait seul jusqu'ici) + les quelques réglages
 * qu'une appli a le droit de toucher : volume, veille de l'écran et luminosité (autorisation
 * « Modifier les paramètres système », demandée la première fois), Bluetooth.
 */
public class InfoActivity extends Panel {

    private static final int[] TIMEOUTS_MIN = {1, 5, 10, 15, 30, 60, 120, 240};
    private static String gpu;

    @Override
    protected String title() {
        return "INFOS SYSTEME";
    }

    @Override
    protected void build() {
        section("FREE_TV");
        info("VERSION DU LAUNCHER", Version.NAME + " (" + Version.CODE + ")");
        action("NOUVEAUTES", ">", new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(InfoActivity.this).setTitle("NOUVEAUTES").setMessage(Version.CHANGES).setPositiveButton("OK", null).show();
            }
        });
        long boot = cfg.prefs().getLong("bootToHome", 0);
        if (boot > 0) {
            info("ACCUEIL PRET APRES LE DEMARRAGE", (boot / 1000) + " S");
        }
        info("MODE SANS ECHEC", Diag.safeMode(this) ? "ACTIF" : "NON");

        section("APPAREIL");
        infos(SysInfo.device(this));
        link("RECHERCHER UNE MISE A JOUR SYSTEME", new Intent("android.settings.SYSTEM_UPDATE_SETTINGS"),
            new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
        note("Le firmware s'installe uniquement par le systeme d'origine (signature du constructeur).");

        section("PROCESSEUR");
        infos(SysInfo.cpu(this));
        if (gpu == null) {
            String g = SysInfo.gpu();
            gpu = g == null ? "?" : g;
        }
        info("GPU", gpu);
        List<String[]> temps = SysInfo.thermal();
        if (temps.isEmpty()) {
            info("TEMPERATURE", "NON ACCESSIBLE");
        } else {
            infos(temps);
        }

        section("MEMOIRE ET STOCKAGE");
        infos(SysInfo.memory(this));
        link("GERER LE STOCKAGE", new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));

        section("AFFICHAGE");
        infos(SysInfo.display(this));
        screenTimeout();
        brightness();
        link("REGLAGES D'AFFICHAGE (RESOLUTION, HDR, ECHELLE)", new Intent(Settings.ACTION_DISPLAY_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
        note("Resolution, frequence, HDR, mise a l'echelle et overscan se choisissent dans les reglages du constructeur.");

        section("SON");
        row("VOLUME", "<  " + SysInfo.volume(this) + "  >", new Runnable() {
            @Override public void run() {
                Actions.volume(InfoActivity.this, AudioManager.ADJUST_RAISE);
                render();
            }
        }, new Runnable() {
            @Override public void run() {
                Actions.volume(InfoActivity.this, AudioManager.ADJUST_LOWER);
                render();
            }
        });
        action("COUPER / REMETTRE LE SON", ">", new Runnable() {
            @Override public void run() {
                Actions.run(InfoActivity.this, "mute");
                render();
            }
        });
        List<String[]> audio = SysInfo.audio(this);
        if (!audio.isEmpty()) {
            infos(audio.subList(1, audio.size()));
        }
        link("SORTIE AUDIO / PASSTHROUGH / DOLBY", new Intent(Settings.ACTION_SOUND_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
        note("Choix de la sortie (TV, HDMI ARC/eARC, Bluetooth) : reglages son d'Android, l'appli n'a pas le droit de forcer la sortie.");

        section("RESEAU");
        infos(SysInfo.network(this));
        link("REGLAGES RESEAU", new Intent(Settings.ACTION_WIFI_SETTINGS), new Intent(Settings.ACTION_WIRELESS_SETTINGS));

        section("BLUETOOTH");
        infos(SysInfo.bluetooth(this));
        action("ACTIVER / DESACTIVER", ">", new Runnable() {
            @Override public void run() {
                Actions.bluetooth(InfoActivity.this);
            }
        });
        link("ASSOCIER UN APPAREIL", new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));

        section("CAPACITES DE LA TV");
        infos(SysInfo.features(this));

        section("DIAGNOSTIC");
        info("PLANTAGES DU LAUNCHER (TOTAL)", String.valueOf(Diag.crashTotal(this)));
        String opens = Diag.opens(this);
        if (!opens.isEmpty()) {
            for (String l : opens.split("\n")) {
                int sp = l.lastIndexOf(' ', l.length() - 4);
                info(sp > 0 ? "OUVERTURE " + l.substring(0, sp) : l, sp > 0 ? l.substring(sp + 1) : "");
            }
            note("Delai entre l'appui sur OK et l'affichage de l'appli (approximatif).");
        }
        action("VOIR LE JOURNAL", ">", new Runnable() {
            @Override public void run() {
                String t = Diag.tail(InfoActivity.this, 6000);
                new AlertDialog.Builder(InfoActivity.this).setTitle("JOURNAL").setMessage(t.isEmpty() ? "(vide)" : t).setPositiveButton("OK", null).show();
            }
        });
        action("EXPORTER UN RAPPORT", ">", new Runnable() {
            @Override public void run() {
                try {
                    File f = Diag.export(InfoActivity.this);
                    new AlertDialog.Builder(InfoActivity.this).setTitle("RAPPORT ENREGISTRE")
                        .setMessage(f.getAbsolutePath() + "\n\nDepuis le PC :\nadb pull " + f.getAbsolutePath())
                        .setPositiveButton("OK", null).show();
                } catch (Exception e) {
                    Ui.toast(InfoActivity.this, "ECHEC : " + e.getMessage());
                }
            }
        });
        action("EFFACER LE JOURNAL", ">", new Runnable() {
            @Override public void run() {
                Diag.clear(InfoActivity.this);
                render();
            }
        });
        note("Les plantages des AUTRES applis ne sont pas visibles par une appli normale (journal systeme reserve).");
    }

    // ------------------------------------------------------------------ réglages système modifiables

    private boolean canWrite() {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this);
    }

    private void askWrite() {
        Ui.toast(this, "AUTORISE FREE_TV A MODIFIER LES PARAMETRES SYSTEME");
        Ui.open(this, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())),
            new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS));
    }

    private void screenTimeout() {
        int cur;
        try {
            cur = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT);
        } catch (Exception e) {
            cur = -1;
        }
        final int now = cur;
        String label = cur < 0 ? "?" : cur >= Integer.MAX_VALUE / 2 ? "JAMAIS" : (cur / 60000) + " MIN";
        row("MISE EN VEILLE DE L'ECRAN", "<  " + label + "  >", new Runnable() {
            @Override public void run() {
                stepTimeout(now, 1);
            }
        }, new Runnable() {
            @Override public void run() {
                stepTimeout(now, -1);
            }
        });
    }

    private void stepTimeout(int cur, int d) {
        if (!canWrite()) {
            askWrite();
            return;
        }
        int i = 0;
        for (int k = 0; k < TIMEOUTS_MIN.length; k++) {
            if (TIMEOUTS_MIN[k] * 60000 <= cur) {
                i = k;
            }
        }
        i = Math.max(0, Math.min(TIMEOUTS_MIN.length - 1, i + d));
        try {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, TIMEOUTS_MIN[i] * 60000);
            Diag.log(this, "VEILLE ECRAN -> " + TIMEOUTS_MIN[i] + " MIN");
        } catch (Exception e) {
            Ui.toast(this, "REFUSE PAR ANDROID");
        }
        render();
    }

    private void brightness() {
        int cur;
        try {
            cur = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
        } catch (Exception e) {
            return; // pas de luminosité logicielle sur cette TV
        }
        final int now = cur;
        row("LUMINOSITE", "<  " + Math.round(cur * 100f / 255) + " %  >", new Runnable() {
            @Override public void run() {
                stepBrightness(now, 25);
            }
        }, new Runnable() {
            @Override public void run() {
                stepBrightness(now, -25);
            }
        });
    }

    private void stepBrightness(int cur, int d) {
        if (!canWrite()) {
            askWrite();
            return;
        }
        try {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(10, Math.min(255, cur + d)));
        } catch (Exception e) {
            Ui.toast(this, "REFUSE PAR ANDROID");
        }
        render();
    }
}
